# 电商秒杀系统（Shop Seckill）

一个基于 Spring Boot 的前后端一体电商项目，核心亮点是**高并发秒杀链路**：
Redis Lua 原子扣减预库存 → Redis Stream 消费者组异步下单 → 消费者幂等落库，
保证「不超卖、不少卖、不重复下单」。

同时具备完整的普通电商功能：JWT 登录鉴权、商品浏览/搜索/分类、购物车（多规格）、
下单/取消订单、收货地址管理、头像上传、Redis 缓存加速。

## 技术栈

| 层次 | 技术 |
| --- | --- |
| 语言/运行时 | Java 21 |
| 框架 | Spring Boot 4.2.0（Web MVC、Data JPA、Security、Cache、Data Redis、Thymeleaf） |
| 数据库 | MySQL 8.0（JPA `ddl-auto: update` 自动建表） |
| 缓存 | Redis 5（预库存、商品缓存、一人一单去重标记） |
| 消息队列 | Redis Stream + 消费者组（替代 RabbitMQ，XADD / XREADGROUP / XACK） |
| 鉴权 | Spring Security + 自签 JWT（无状态 Token 过滤器） |
| 前端 | Thymeleaf 服务端渲染 + 原生 JS |
| 构建 | Maven |

> 中间件只用 **MySQL + Redis 两个组件**，全部原生安装在 Windows 上独立运行，不依赖 Docker。
> 这样做的取舍：Redis Stream 已具备消息持久化、消费者组和 ACK 语义，足够支撑秒杀异步下单，
> 因此不再引入 RabbitMQ（省掉 Erlang 依赖和额外 5672/15672 端口）。

## 秒杀核心设计

```
客户端 POST /api/seckill/{productId}
        │
        ├─ 1. 登录校验（JWT）
        ├─ 2. 去重锁：SET NX seckill:lock:{pid}:{uid}（一人一单，TTL 10 分钟）
        ├─ 3. Redis Lua 脚本原子执行：
        │       - GET 预库存，<= 0 直接返回售罄
        │       - DECR seckill:stock:{pid}
        ├─ 4. 扣减成功 → XADD seckill:order:stream 投递下单消息
        └─ 5. 立即返回「排队中，请求已提交」
                │
                ▼
        消费者 SeckillConsumer（@Scheduled 轮询 XREADGROUP）
        - 以消费者组 seckill-group 身份读取，消息进入 Pending 列表
        - 按 messageId 幂等：t_seckill_message 唯一键 + 存在性校验
        - 数据库库存扣减 + 创建订单 + 订单明细（同一事务）
        - 落库失败回补 Redis 预库存，避免「库存扣了订单没生成」
        - 处理结束 XACK 确认，Pending 归零
```

关键点：

- **原子性**：库存判断与扣减在同一个 Lua 脚本内完成，避免「查-改」竞态导致的超卖。
- **削峰**：请求只打 Redis，真正的数据库写操作由消费者按自身能力消费。
- **幂等**：消费者落库前按 `messageId` 二次校验，重复投递不会生成重复订单。
- **可靠投递**：Stream + 消费者组，消息进入 Pending 直到 XACK，进程崩溃后可从 Pending 恢复。
- **可观测**：`GET /api/seckill/stats/{productId}` 返回预库存 / 数据库库存 / 订单数 / 消息数，可随时对账。

## 目录结构

```
shop/
├── src/main/java/com/ecommerce/shop/
│   ├── controller/      # REST 接口 + 页面路由
│   ├── service/         # 业务逻辑（SeckillService 秒杀核心、SeckillOrderProcessor 落库事务）
│   ├── listener/        # Redis Stream 消费者（SeckillConsumer）
│   ├── repository/      # Spring Data JPA
│   ├── entity/          # 实体：用户、商品、购物车、订单、地址、秒杀消息
│   ├── security/        # JWT 过滤器、认证入口、当前用户工具
│   ├── config/          # Security / Redis Stream / 缓存 / 演示数据初始化
│   └── common/          # 统一返回体 Result
├── src/main/resources/
│   ├── application.yml  # 数据源、Redis、缓存、JWT 配置
│   ├── data/products.json # 1000 条演示商品数据（首次启动自动导入）
│   ├── static/          # 商品图片、CSS、JS
│   └── templates/       # 列表页、详情页、商品卡片
├── 启动.bat / 停止.bat   # 原生环境下的一键启停
└── pom.xml
```

## 快速开始

### 1. 准备中间件（原生安装，二选一）

**A. 使用本机已装好的原生服务（推荐）**

| 组件 | 安装位置 | 启动方式 | 端口 |
| --- | --- | --- | --- |
| MySQL 8.0 | `D:\dev\mysql-8.0.28-winx64` | Windows 服务 `MySQL80`（开机自启） | 3306 |
| Redis 5.0 | `D:\dev\redis` | 登录自启，或双击 `redis-server.exe` | 6379 |

MySQL 服务启停：

```powershell
net start MySQL80     # 启动
net stop  MySQL80     # 停止
```

Redis 手动启动与连通性验证：

```powershell
D:\dev\redis\redis-server.exe D:\dev\redis\redis.windows.conf
D:\dev\redis\redis-cli.exe ping     # 返回 PONG 即正常
```

**B. 自行安装**

MySQL 8.0 与 Redis 5+ 均可从官网下载 Windows 版独立安装，按上表端口监听即可，
不需要 Docker，也不需要 RabbitMQ。

### 2. 数据库准备

首次启动应用会自动建表并导入 1000 条商品与 3 个演示账号，只要保证：

- MySQL 中存在库 `ecommerce`（字符集 `utf8mb4`）
- 账号密码与 `application.yml` 默认值一致，或用环境变量覆盖

建库语句：

```sql
CREATE DATABASE IF NOT EXISTS ecommerce DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
```

`src/main/resources/application.yml` 中的数据库账号密码使用环境变量占位：

```yaml
username: ${DB_USERNAME:root}
password: ${DB_PASSWORD:Root@123456}
```

生产环境请务必通过环境变量覆盖，并修改 `APP_JWT_SECRET`：

```powershell
$env:DB_USERNAME="your_user"
$env:DB_PASSWORD="your_password"
$env:APP_JWT_SECRET="your_long_random_secret"
```

### 3. 启动应用

方式一，一键脚本（Windows）：

```powershell
.\启动.bat
```

脚本会依次检查 MySQL 服务、Redis 连通性，然后启动应用。

方式二，使用 Maven：

```powershell
.\mvnw.cmd spring-boot:run
```

方式三，打包后运行：

```powershell
.\mvnw.cmd clean package -DskipTests
java -jar target\shop-0.0.1-SNAPSHOT.jar
```

启动成功后访问 <http://localhost:8080>。

### 4. 默认账号

| 账号 | 密码 | 角色 |
| --- | --- | --- |
| admin | admin123 | ADMIN（可初始化秒杀库存、查看统计） |
| userA | 123456 | USER |
| userB | 123456 | USER |

## 主要接口

| 方法 | 路径 | 说明 | 权限 |
| --- | --- | --- | --- |
| POST | `/api/auth/register` | 注册 | 公开 |
| POST | `/api/auth/login` | 登录，返回 JWT | 公开 |
| GET | `/api/auth/me` | 当前用户信息 | 登录 |
| GET | `/api/product/list` | 商品列表（分页/搜索/分类） | 公开 |
| GET | `/api/product/{id}` | 商品详情 | 公开 |
| GET | `/api/product/categories` | 分类列表 | 公开 |
| GET | `/api/product/hot` | 热门商品 | 公开 |
| POST | `/api/cart/items` | 加入购物车 | 登录 |
| POST | `/api/orders/buy-now` | 立即购买 | 登录 |
| POST | `/api/orders/selected` | 购物车结算 | 登录 |
| GET | `/api/orders/{orderNo}` | 订单详情 | 登录 |
| POST | `/api/seckill/{productId}` | **秒杀抢购**（一人一单） | 登录 |
| POST | `/api/seckill/init/{productId}?stock=10` | 初始化秒杀预库存 | ADMIN |
| POST | `/api/seckill/stress/{productId}?nonce=xxx` | 压测入口（绕过一人一单） | ADMIN |
| GET | `/api/seckill/stats/{productId}` | 秒杀对账统计 | ADMIN |

## 秒杀功能自测

```powershell
# 1. 管理员登录拿 token
$login = Invoke-RestMethod -Uri "http://localhost:8080/api/auth/login" -Method Post `
  -ContentType "application/json" -Body '{"username":"admin","password":"admin123"}'
$H = @{ Authorization = "Bearer $($login.data.token)" }

# 2. 初始化 10 件秒杀库存
Invoke-RestMethod -Uri "http://localhost:8080/api/seckill/init/1?stock=10" -Method Post -Headers $H

# 3. 发起抢购 → 返回「排队中，请求已提交」
Invoke-RestMethod -Uri "http://localhost:8080/api/seckill/1" -Method Post -Headers $H

# 4. 立即重复抢 → 409「请勿重复提交秒杀请求」
# 5. 库存为 0 时抢 → 409「已售罄」

# 6. 对账：预库存、数据库库存、订单数、消息数应一致
Invoke-RestMethod -Uri "http://localhost:8080/api/seckill/stats/1" -Headers $H
```

### 实测结果

单请求链路（商品 1，库存 5）：

| 阶段 | 预库存 | 数据库库存 | 秒杀订单数 | 消息数 |
| --- | --- | --- | --- | --- |
| 抢购前 | 5 | 5 | 0 | 0 |
| 抢购后 | 4 | 4 | 1 | 1 |

100 并发压测（商品 2，库存 10，`stress` 接口 + 唯一 nonce）：

| 指标 | 结果 |
| --- | --- |
| 总耗时 | 0.49 秒 |
| 成功（code=200） | 10 次 |
| 售罄（code=409） | 90 次 |
| 最终预库存 | 0 |
| 最终数据库库存 | 0 |
| 秒杀订单数 | 10 |
| Stream 消息数 | 10 |
| Stream Pending | 0（全部已 ACK） |

结论：**恰好 10 单成交，无超卖、无少卖，扣减数 = 订单数 = 消息数**。

## 注意事项

- **不要提交构建产物**：`target/`、`*.jar`、日志与 `backend.pid` 已在 `.gitignore` 中排除。
- **数据库口令**：`application.yml` 只保留本地开发默认值，真实环境务必用环境变量注入。
- **JDK 版本**：项目以 Java 21 编译，使用 Java 21+ 运行；JDK 24 实测亦可正常运行。
- **秒杀降级开关**：把 `app.seckill.enabled` 设为 `false` 可关闭 Stream 消费者，
  此时普通电商功能完全可用，仅秒杀下单不执行。
- **重置演示数据**：
  - Redis：`SET seckill:stock:1 10`、`DEL shop:product:id::1`
  - MySQL：删除 `t_order`、`t_order_item`、`t_seckill_message` 表数据
  - Stream：`DEL seckill:order:stream`（消费组需重启应用后自动重建）
