# 电商秒杀系统（Shop Seckill）

一个基于 Spring Boot 的前后端一体电商演示项目，核心亮点是**高并发秒杀链路**：
Redis Lua 原子扣减预库存 → RabbitMQ 异步下单 → 消费者幂等落库，保证「不超卖、不重复下单」。

同时具备完整的普通电商功能：JWT 登录鉴权、商品浏览/搜索/分类、购物车（多规格）、
下单/取消订单、收货地址管理、头像上传、Redis 缓存加速。

## 技术栈

| 层次 | 技术 |
| --- | --- |
| 语言/运行时 | Java 21 |
| 框架 | Spring Boot 4.2.0（Web MVC、Data JPA、Security、Cache、AMQP、Thymeleaf） |
| 数据库 | MySQL 8.0（JPA `ddl-auto: update` 自动建表） |
| 缓存 | Redis 7（预库存、商品缓存、一人一单去重标记） |
| 消息队列 | RabbitMQ 3（秒杀订单异步落库，direct 交换机 + 持久化队列） |
| 鉴权 | Spring Security + 自签 JWT（无状态 Token 过滤器） |
| 前端 | Thymeleaf 服务端渲染 + 原生 JS |
| 构建 | Maven |

## 秒杀核心设计

```
客户端 POST /api/seckill/{productId}
        │
        ├─ 1. 登录校验（JWT）
        ├─ 2. Redis Lua 脚本原子执行：
        │       - 判断 seckill:user:{pid}:{uid} 是否已抢 → 一人一单
        │       - DECR seckill:stock:{pid}，库存 < 0 自动回滚并返回售罄
        ├─ 3. 扣减成功 → 投递消息到 RabbitMQ（seckill.exchange / seckill.order.queue）
        └─ 4. 立即返回「排队中，请求已提交」
                │
                ▼
        消费者 SeckillConsumer 异步处理
        - 幂等校验（同一用户同一商品只落一单）
        - 数据库库存扣减 + 创建订单 + 订单明细
        - 事务提交后才算真正下单成功
```

关键点：

- **原子性**：库存判断与扣减在同一个 Lua 脚本内完成，避免「查-改」竞态导致的超卖。
- **削峰**：请求只打 Redis，真正的数据库写操作由 MQ 消费者按自身能力消费。
- **幂等**：消费者落库前二次校验，重复消息不会生成重复订单。
- **可观测**：`GET /api/seckill/stats/{productId}` 返回预库存 / 数据库库存 / 订单数 / 消息数，方便答辩演示对账。

## 目录结构

```
shop/
├── src/main/java/com/ecommerce/shop/
│   ├── controller/      # REST 接口 + 页面路由
│   ├── service/         # 业务逻辑（含 SeckillService 秒杀核心）
│   ├── listener/        # RabbitMQ 消费者（SeckillConsumer）
│   ├── repository/      # Spring Data JPA
│   ├── entity/          # 实体：用户、商品、购物车、订单、地址、秒杀消息
│   ├── security/        # JWT 过滤器、认证入口、当前用户工具
│   ├── config/          # Security / RabbitMQ / 缓存 / 演示数据初始化
│   └── common/          # 统一返回体 Result
├── src/main/resources/
│   ├── application.yml  # 数据源、Redis、RabbitMQ、JWT 配置
│   ├── data/products.json # 1000 条演示商品数据（首次启动自动导入）
│   ├── static/          # 商品图片、CSS、JS
│   └── templates/       # 列表页、详情页、商品卡片
├── docker-compose.yml   # MySQL + Redis + RabbitMQ 一键启动
└── pom.xml
```

## 快速开始

### 1. 启动中间件（MySQL / Redis / RabbitMQ）

```bash
docker compose up -d
```

等待约 30 秒，三个容器变为 `healthy`：

```bash
docker ps
# shop-mysql / shop-redis / shop-rabbitmq
```

### 2. 配置（可选）

`src/main/resources/application.yml` 中的数据库账号密码使用环境变量占位，默认值与 `docker-compose.yml` 一致，开箱即用：

```yaml
username: ${DB_USERNAME:root}
password: ${DB_PASSWORD:Root@123456}
```

生产环境请务必通过环境变量覆盖，并修改 `APP_JWT_SECRET`：

```bash
export DB_USERNAME=your_user
export DB_PASSWORD=your_password
export APP_JWT_SECRET=your_long_random_secret
```

### 3. 启动应用

方式一，使用 Maven：

```bash
./mvnw spring-boot:run         # Windows: mvnw.cmd spring-boot:run
```

方式二，打包后运行：

```bash
./mvnw clean package -DskipTests
java -jar target/shop-0.0.1-SNAPSHOT.jar
```

启动成功后访问 <http://localhost:8080>。

首次启动会自动建表并导入 1000 条演示商品与 3 个演示账号。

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

```bash
# 1. 管理员登录并初始化 10 件库存
curl -X POST http://localhost:8080/api/auth/login \
  -H "Content-Type: application/json" \
  -d "{\"username\":\"admin\",\"password\":\"admin123\"}"

curl -X POST "http://localhost:8080/api/seckill/init/1?stock=10" \
  -H "Authorization: Bearer <admin_token>"

# 2. 普通用户抢购
curl -X POST http://localhost:8080/api/seckill/1 \
  -H "Authorization: Bearer <user_token>"
# → {"code":200,"message":"success","data":"排队中，请求已提交"}

# 3. 立即重复抢 → 409「请勿重复提交秒杀请求」
# 4. 库存为 0 时抢 → 409「已售罄」

# 5. 对账：预库存、数据库库存、订单数、消息数应一致
curl "http://localhost:8080/api/seckill/stats/1" \
  -H "Authorization: Bearer <admin_token>"
```

实测结果（本地 Docker 环境）：

- 初始化库存 10 → Redis 预库存 10
- 抢购 1 次后：预库存 9、数据库库存 9、秒杀订单 1、MQ 消息 1
- 重复抢购被 409 拦截，未产生多余订单
- 启动日志无 ERROR、无异常堆栈

## 注意事项

- **不要提交构建产物**：`target/`、`*.jar`、日志与 `backend.pid` 已在 `.gitignore` 中排除。
- **数据库口令**：`application.yml` 只保留本地开发默认值，真实环境务必用环境变量注入。
- **JDK 版本**：项目以 Java 21 编译，使用 Java 21+ 运行；JDK 24 实测亦可正常运行。
- **RabbitMQ 管理台**：<http://localhost:15672>，账号密码 `guest / guest`。
- **RabbitMQ 不可用时**：可把 `app.seckill.enabled` 设为 `false`，关闭消费者监听，避免连接重试告警（此时秒杀功能不可用）。
- **重置演示数据**：`SET seckill:stock:1 10`（Redis）、`DEL shop:product:id::1`（清商品缓存），或删除 MySQL 中 `t_order`、`t_order_item`、`t_seckill_message` 表数据。
