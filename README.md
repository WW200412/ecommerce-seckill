# 电商秒杀系统（E-commerce Seckill）

一个基于 Spring Boot 3.x / Java 21 的前后端一体电商系统，核心是**高并发秒杀链路**：
Redis Lua 原子扣减预库存 → RabbitMQ 异步下单 → 消费者幂等落库 → 对账接口验证，
做到「不超卖、不少卖、不重复下单、消息不丢」。

除秒杀外，还包含完整电商功能：JWT 登录鉴权、商品浏览/搜索/分类、购物车（多规格）、
下单与取消、收货地址、头像上传、Redis 商品缓存。

> **本机中间件全部原生安装、各自独立运行，不使用 Docker。**
> MySQL 8.0（服务 `MySQL80`）、Redis 5.0（`D:\dev\redis`）、RabbitMQ 3.13（服务 `RabbitMQ`）。

---

## 一、技术栈

| 层次 | 技术 | 说明 |
| --- | --- | --- |
| 语言 / 运行时 | Java 21（JDK 24 亦可运行） | `pom.xml` 中 `release=21` |
| 框架 | Spring Boot 4.2.0 | Web MVC、Data JPA、Security、Cache、Data Redis、AMQP、Thymeleaf |
| 数据库 | MySQL 8.0 | JPA `ddl-auto: update` 自动建表，首次启动导入 1000 条商品 |
| 缓存 / 预库存 | Redis 5.0 | Lua 原子扣减、一人一单锁、商品缓存、AOF 持久化 |
| 消息队列 | **RabbitMQ 3.13**（Erlang OTP 26） | Direct 交换机 + 持久化队列， Publisher Confirm + Return |
| 鉴权 | Spring Security + 自签 JWT | 无状态 Token 过滤器 |
| 前端 | Thymeleaf + 原生 JS | 服务端渲染，页面可直接刷新看库中最新数据 |
| 压测 | **Apache JMeter 5.6.3** | `jmeter/seckill_stress.jmx`，无 GUI 命令行执行 |
| 构建 | Maven | 产物 `target/shop-0.0.1-SNAPSHOT.jar` |

---

## 二、秒杀核心链路

```
客户端 POST /api/seckill/{productId}
        │
        ├─ 1. JWT 登录校验
        ├─ 2. 一人一单：SET seckill:lock:{pid}:{uid} NX EX 600
        ├─ 3. Redis Lua 脚本原子扣减预库存 seckill:stock:{pid}
        │       └─ 库存不足 → 直接返回「已售罄」(409)，请求根本不落库
        ├─ 4. 扣减成功 → rabbitTemplate.convertAndSend
        │       exchange=seckill.exchange  routingKey=seckill.order
        │       消息体 SeckillMessage{messageId, userId, productId, timestamp}
        │       投递属性：MessageDeliveryMode.PERSISTENT（持久化）
        └─ 5. 立即返回「排队中，请求已提交」——响应时间与数据库无关
                │
                ▼
        RabbitMQ 队列 seckill.order.queue（持久化队列）
                │
                ▼
消费者 SeckillConsumer（@RabbitListener，并发 1~5，auto ack）
        ├─ 幂等第一层：messageRepository.existsByMessageId() 已存在则直接返回
        ├─ 幂等第二层：t_seckill_message.message_id 唯一索引，插入冲突 DuplicateKeyException 也直接返回
        ├─ @Transactional：创建订单 + 订单明细 + 扣数据库库存（同一事务）
        ├─ 落库异常（如数据库库存不足）→ INCR 回补 Redis 预库存，保证「扣减数 = 有效订单数」
        └─ 方法正常返回 → Spring AMQP 自动 ACK；抛异常 → 按配置重试 3 次后进死信/丢弃并记录日志
```

**四个关键点：**

| 问题 | 解决手段 |
| --- | --- |
| 超卖 | 判断 + 扣减在同一个 Lua 脚本内原子完成，不经过 Java 层「先查后改」 |
| 少卖 | 投递异常回补预库存；消费落库异常回补预库存 |
| 重复下单 | `messageId` 幂等（应用层存在性判断 + 数据库唯一索引双保险） |
| 消息丢失 | 队列 durable + 消息 PERSISTENT + `publisher-confirm-type: correlated` + `publisher-returns: true` |

**可观测（对账）：**

```
GET /api/seckill/stats/{productId}   →  dbStock / redisPreStock / orderCount / seckillOrderCount / mqMessageCount
```

五个数字互相对得上，就说明链路没有超卖、没有少卖、没有重复消费。

---

## 三、目录结构

```
shop/
├── src/main/java/com/ecommerce/shop/
│   ├── controller/      # REST 接口 + 页面路由（ProductController、SeckillController…）
│   ├── service/         # 业务逻辑（SeckillService 秒杀核心、OrderService 下单事务）
│   ├── listener/        # SeckillConsumer：@RabbitListener 消费者
│   ├── config/          # RabbitConfig（交换机/队列/绑定/Confirm/Return）、Security、Redis、缓存
│   ├── repository/      # Spring Data JPA
│   ├── entity/          # User / Product / CartItem / Order / OrderItem / Address / SeckillMessage
│   ├── dto/             # SeckillMessage 等消息体
│   ├── security/        # JWT 过滤器、认证入口、当前用户工具
│   └── common/          # 统一返回体 Result
├── src/main/resources/
│   ├── application.yml  # MySQL / Redis / RabbitMQ / Cache / JWT 配置
│   ├── data/products.json # 1000 条演示商品，首次启动自动导入
│   ├── static/          # 商品图片、CSS、JS
│   └── templates/       # 商品列表页、详情页、卡片
├── jmeter/
│   └── seckill_stress.jmx # JMeter 秒杀压测脚本（登录→重置库存→并发抢购）
├── 启动.bat / 停止.bat    # 原生环境一键启停（含三个中间件健康检查）
└── pom.xml
```

---

## 四、快速开始

### 1. 中间件（三件套，原生安装，不用 Docker）

| 组件 | 安装位置 | 启动方式 | 端口 |
| --- | --- | --- | --- |
| MySQL 8.0.28 | `D:\dev\mysql-8.0.28-winx64` | Windows 服务 `MySQL80`（开机自启） | 3306 |
| Redis 5.0.14 | `D:\dev\redis` | 登录自启（注册表 Run + 启动文件夹 vbs） | 6379 |
| RabbitMQ 3.13.7 | `C:\Program Files\RabbitMQ Server\rabbitmq_server-3.13.7` | Windows 服务 `RabbitMQ`（开机自启） | 5672 / 15672 |
| Erlang OTP 26.2.5.6 | `C:\Program Files\Erlang OTP` | RabbitMQ 的运行依赖 | — |

一键启停：

```powershell
net start MySQL80            # MySQL
net stop  MySQL80
D:\dev\redis\redis-cli.exe ping   # Redis 连通性（先启动 redis-server.exe）
net start RabbitMQ           # RabbitMQ
net stop  RabbitMQ
```

RabbitMQ 管理台（浏览器）：<http://localhost:15672>，默认账号 `guest / guest`（仅本机可登录）。

```powershell
# 启用管理插件（首次安装后执行一次）
& "C:\Program Files\RabbitMQ Server\rabbitmq_server-3.13.7\sbin\rabbitmq-plugins.bat" enable rabbitmq_management
# 查看队列堆积、消费者数、消息速率
& "...\sbin\rabbitmqctl.bat" list_queues name messages consumers
```

> 注意：RabbitMQ 必须先装 Erlang（版本要求 OTP 26+），且 `ERLANG_HOME` 指向 Erlang 安装目录。
> 安装顺序反了会出现服务启动失败（`ERLANG_HOME not set`）。

### 2. 数据库准备

首次启动会自动建表并导入 1000 条商品 + 3 个演示账号，只需保证库存在：

```sql
CREATE DATABASE IF NOT EXISTS ecommerce DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
```

`application.yml` 中的口令使用环境变量占位，未设置时走本机默认值：

```yaml
username: ${DB_USERNAME:root}
password: ${DB_PASSWORD:Root@123456}
```

生产环境务必覆盖（同时换掉 `APP_JWT_SECRET`）：

```powershell
$env:DB_USERNAME="your_user"
$env:DB_PASSWORD="your_password"
$env:APP_JWT_SECRET="your_long_random_secret"
```

### 3. 启动应用

```powershell
.\启动.bat            # 推荐：依次检查 MySQL80 → Redis → RabbitMQ，再启动 jar
```

脚本会逐个检查三个中间件，缺哪个就尝试拉起来，全部就绪后才启动应用。
也可以手动：

```powershell
# 方式一：Maven 直接跑
.\mvnw.cmd spring-boot:run

# 方式二：打包后运行（本机 JAVA_HOME=D:\Java）
$env:JAVA_HOME="D:\Java"
.\mvnw.cmd clean package -DskipTests
java -jar target\shop-0.0.1-SNAPSHOT.jar
```

启动成功后访问 <http://localhost:8080>（商品列表页数据直读 MySQL，刷新即最新）。

### 4. 默认账号

| 账号 | 密码 | 角色 |
| --- | --- | --- |
| admin | admin123 | ADMIN（初始化秒杀库存、查看对账统计、压测入口） |
| userA | 123456 | USER |
| userB | 123456 | USER |

---

## 五、主要接口

| 方法 | 路径 | 说明 | 权限 |
| --- | --- | --- | --- |
| POST | `/api/auth/register` | 注册 | 公开 |
| POST | `/api/auth/login` | 登录，返回 JWT | 公开 |
| GET | `/api/auth/me` | 当前用户 | 登录 |
| GET | `/api/product/list` | 商品列表（分页/搜索/分类） | 公开 |
| GET | `/api/product/{id}` | 商品详情 | 公开 |
| POST | `/api/cart/items` | 加入购物车 | 登录 |
| POST | `/api/orders/buy-now` | 立即购买 | 登录 |
| POST | `/api/orders/selected` | 购物车结算 | 登录 |
| GET | `/api/orders/{orderNo}` | 订单详情 | 登录 |
| POST | `/api/seckill/{productId}` | **秒杀抢购**（一人一单） | 登录 |
| POST | `/api/seckill/init/{productId}?stock=N` | 初始化/重置秒杀预库存 | ADMIN |
| POST | `/api/seckill/stress/{productId}?nonce=xxx` | 压测入口（绕过一人一单，nonce 去重） | ADMIN |
| GET | `/api/seckill/stats/{productId}` | 秒杀对账统计 | ADMIN |

---

## 六、秒杀自测（手工）

```powershell
$B = "http://localhost:8080"
$login = Invoke-RestMethod "$B/api/auth/login" -Method Post -ContentType "application/json" `
         -Body '{"username":"admin","password":"admin123"}'
$H = @{ Authorization = "Bearer $($login.data.token)" }

# 1. 初始化 10 件秒杀库存（同时写 Redis 预库存 + 数据库库存）
Invoke-RestMethod "$B/api/seckill/init/1?stock=10" -Method Post -Headers $H

# 2. 抢购一次 → 「排队中，请求已提交」
Invoke-RestMethod "$B/api/seckill/1" -Method Post -Headers $H

# 3. 立刻再抢 → 409 「请勿重复提交秒杀请求」（一人一单）
# 4. 抢光后再抢 → 409 「已售罄」

# 5. 对账
Invoke-RestMethod "$B/api/seckill/stats/1" -Headers $H
```

---

## 七、JMeter 秒杀压测

压测脚本：`jmeter/seckill_stress.jmx`，三个线程组阶段：

1. **准备阶段（1 线程）**：`POST /api/auth/login` 取 token → `POST /api/seckill/init/{id}?stock=N` 重置库存
2. **压测阶段（N 线程，ramp 1 秒）**：`POST /api/seckill/stress/{id}?nonce=${__UUID()}` 并发抢购
3. **汇总报告**：输出 TPS、平均/90%/99% 响应时间、错误率

命令行执行（无 GUI，结果落 `.jtl` 并生成 HTML 报告）：

```powershell
cd "D:\Web Work\shop_extracted\shop"
D:\dev\jmeter\apache-jmeter-5.6.3\bin\jmeter.bat -n -t jmeter\seckill_stress.jmx `
  -JTHREADS=200 -JSTOCK=100 -JPRODUCT_ID=1 `
  -l result.jtl -e -o report
```

| 参数 | 含义 | 默认 |
| --- | --- | --- |
| `-JTHREADS` | 并发线程数 | 200 |
| `-JSTOCK` | 重置的秒杀库存 | 100 |
| `-JPRODUCT_ID` | 压测商品 ID | 1 |
| `-JRAMP` | 线程爬坡秒数 | 1 |

报告打开：`report\index.html`。

**为什么用 `/stress` 接口压测**：真实 `/api/seckill/{id}` 有「一人一单」限制，
同一个 token 只能成功一次，压不出并发。`/stress` 用唯一 `nonce` 生成独立锁 key，
专门用于压测，且仅 ADMIN 可调用。

### 实测结果（本机，200 并发 / 库存 100）

| 指标 | 实测值 |
| --- | --- |
| JMeter 样本数 | 402（200 次线程登录 + 200 次抢购 + 1 次管理员登录 + 1 次初始化库存） |
| 压测总耗时 | 约 2 秒 |
| 吞吐量 | 192 次/秒（含登录请求） |
| 抢购接口平均响应 | 40 ms |
| 抢购接口最大响应 | 622 ms |
| 错误率 | 0.00% |
| 200 次并发结果 | 100 次成功下单 + 100 次售罄（409） |
| Redis 预库存 | 100 → 0 |
| MySQL 库存 | 100 → 0 |
| 秒杀订单数 | 基线 3 → 103（净增恰好 100） |
| MQ 消息数 | 基线 3 → 103（净增恰好 100） |
| 队列堆积 | `seckill.order.queue` messages = 0（全部消费完） |

数据库直查复核：

```sql
SELECT stock FROM t_product WHERE id = 3;              -- 0
SELECT COUNT(*) FROM t_order_item WHERE product_id=3;  -- 103
SELECT COUNT(*) FROM t_seckill_message WHERE product_id=3; -- 103
```

**结论：100 个库存全部卖出，一单不多一单不少；订单数 = 消息数 = 扣减数，无超卖、无少卖、无重复消费。**

---

## 八、注意事项与常见坑

- **字符集**：命令行连 MySQL 必须带 `--default-character-set=utf8mb4`，否则中文显示 `??????`（数据本身没错，只是客户端编码）。
- **Java 版本**：`pom.xml` 声明 `release=21`，用 JDK 21+ 编译；本机 JDK 24 实测可运行。
- **不要用离线构建**：`mvn -o` 会因本地仓库缺包失败，联网构建即可。
- **jar 被占用**：重新打包前先停掉正在运行的 java 进程，否则 `clean` 删不掉 jar。
- **MySQL 服务权限**：`net start MySQL80` 需要管理员权限的终端。
- **RabbitMQ 依赖 Erlang**：`ERLANG_HOME` 必须指向 Erlang 目录，否则服务起不来。
- **Redis 工作目录**：`redis.windows.conf` 里 `dir` 已设为 `D:/dev/redis/data`，避免 `dump.rdb` 落在项目目录被误提交。
- **不要提交构建产物**：`target/`、`*.jar`、`*.log`、`*.rdb`、`.env` 已在 `.gitignore` 中排除。
- **秒杀降级开关**：`app.seckill.enabled=false` 可关闭消费者，此时普通电商功能照常，仅秒杀不落单。
- **重置演示数据**：
  - Redis：`SET seckill:stock:1 10`、`DEL shop:product:id::1`
  - MySQL：清空 `t_order` / `t_order_item` / `t_seckill_message`
  - RabbitMQ：`rabbitmqctl purge_queue seckill.order.queue`

---

## 九、License

仅用于学习与技术演示。
