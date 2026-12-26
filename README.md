# 高校自习室座位预约系统

面向高校图书馆和自习室的座位预约与管理系统。学生和教师可以在座位图上选座、排队候补、签到和签退。图书管理员负责到馆核验和日常诉求，超级管理员维护空间、配置权限并监督处理进度。

系统采用 Spring Boot、Vue 3 和 MySQL，前后端分离。预约与候补使用同一数据库事务协调，运行核心功能无需额外部署 Redis 或消息队列。

[本地运行](#本地运行) · [角色与功能](#角色与功能) · [预约与候补](#预约与候补) · [联调验收](#联调验收) · [已有数据库升级](#已有数据库升级) · [开发与测试](#开发与测试) · [部署前检查](#部署前检查)

## 本地运行

以下命令从仓库根目录执行，适用于 Windows PowerShell。已有业务数据时直接阅读[已有数据库升级](#已有数据库升级)，跳过初始化。

### 1. 准备环境

| 工具 | 版本或要求 |
| --- | --- |
| JDK | 17，使用 JDK 编译和运行后端 |
| Maven | 建议 3.9 系列，确保 `mvn -v` 显示正确的 Java 环境 |
| MySQL | 8.0，使用 InnoDB 和 utf8mb4，安装 mysql 命令行客户端 |
| Node.js | 22.22.3 或更高 |
| pnpm | 11 或更高 |

版本依据见 [pom.xml](backend/pom.xml) 和 [package.json](frontend/package.json)。

### 2. 初始化空库

> **仅适用于全新环境。** [schema.sql](backend/src/main/resources/db/schema.sql) 会删除并重建部分表。请先确认当前 MySQL 实例中没有需要保留的 `library_seat_booking` 数据库。脚本内已指定库名，单独切换默认数据库无法隔离数据。

在仓库根目录启动 MySQL 客户端。以下示例使用有建库权限的账号，密码在提示时输入。

```powershell
mysql --default-character-set=utf8mb4 -u root -p
```

在 `mysql>` 提示符下逐行执行。如果出现错误，先处理出错的脚本，再继续下一步。

```sql
source backend/src/main/resources/db/schema.sql
source backend/src/main/resources/db/rbac.sql
source backend/src/main/resources/db/reservation.sql
source backend/src/main/resources/db/engagement.sql
source backend/src/main/resources/db/operations.sql
source backend/src/main/resources/db/permission-policy.sql
source backend/src/main/resources/db/workflow.sql
source backend/src/main/resources/db/booking-concurrency.sql
```

初始化后核对空间数据和预约索引。

```sql
USE library_seat_booking;
SELECT COUNT(*) AS seat_count FROM seat;
SHOW INDEX FROM reservation WHERE Key_name IN ('uk_seat_day_active', 'uk_user_active');
SHOW INDEX FROM reservation_waitlist WHERE Key_name = 'idx_wait_day_queue';
```

全新示例库包含 2 栋楼、5 个楼层、8 个区域和 31 个座位。三个索引名都应出现在查询结果中。组合索引的每一列会单独显示一行。

### 3. 启动后端

默认连接本机 3306 端口的 `library_seat_booking` 库。项目启用了 `local` 配置。在 [资源目录](backend/src/main/resources) 新建 `application-local.yml`，填写实际数据库账号和密码。该文件已被 Git 忽略。

```yaml
spring:
  datasource:
    username: "替换为本机数据库账号"
    password: "替换为本机数据库密码"
```

如果数据库不在本机，另行设置 `spring.datasource.url`。也可以通过环境变量 `SPRING_DATASOURCE_URL`、`SPRING_DATASOURCE_USERNAME`、`SPRING_DATASOURCE_PASSWORD` 覆盖连接参数。

```powershell
cd backend
mvn spring-boot:run
```

后端默认监听 `8080`。开发时未设置 `JWT_SECRET` 会使用进程内随机密钥，重启后需要重新登录。持久部署应通过环境注入至少 32 字节的强随机密钥。

### 4. 启动前端

另开终端，回到仓库根目录。

```powershell
cd frontend
pnpm install
pnpm dev
```

打开 [http://localhost:8848](http://localhost:8848)。开发服务器将 `/api` 请求转发到 `http://localhost:8080`。调整端口时同步检查 [前端开发配置](frontend/.env.development) 和 [后端配置](backend/src/main/resources/application.yml)。

首次使用可选择 `user`、`teacher`、`librarian` 或 `admin` 体验不同角色。示例账号的初始凭据见 [rbac.sql](backend/src/main/resources/db/rbac.sql) 文件头。请勿在对外环境保留默认凭据。

## 角色与功能

| 角色 | 常用入口与操作 |
| --- | --- |
| 学生、教师 | 座位图预约、我的预约、我的候补、通知中心、信誉与违约、申诉、维修申报、建议与投诉 |
| 图书管理员 | 查看师生预约、核实到场后代签到或代签退、管理座位码、发布公告、处理工单、查看本人处理历史、向上汇报 |
| 超级管理员 | 维护楼栋、楼层、区域与座位，管理用户和角色权限，配置开放日历与预约规则，发布公告，查看全部处理进度和汇报 |

以上为默认分工。系统通过用户、角色、权限以及两张关联表管理授权。前端控制菜单和按钮，后端核验账号状态、接口权限、操作角色及数据归属。

- **查询预约**　管理员可在预约管理中按日期和状态查看师生预约，也可以从用户管理进入指定用户的预约历史。
- **提交诉求**　师生将建议、投诉等事项提交给图书管理员。维修申报从本人预约记录中选择座位，申诉关联本人违约记录。
- **跟踪处理**　图书管理员受理、更新进度并记录结果，需要协调时上报超级管理员。超级管理员可以查看处理历史并回复汇报。
- **发布公告**　公告在首页展示，师生也可在通知中心查看。候补成功、签到提醒、违约与信誉变化通过个人通知反馈。

## 预约与候补

首页的“预约规则说明”从后台读取签到时限、暂离时限、违约扣分和黑名单规则。“我的预约”“全体预约管理”和用户管理中的“预约记录”共用五个分类。

| 分类 | 包含记录 |
| --- | --- |
| 全部 | 当前和历史预约，当前有效预约优先显示 |
| 待履约 | 尚未签到的有效预约 |
| 已履约 | 已签到、暂离中或已完成的预约 |
| 已取消 | 已取消的预约 |
| 违约 | 超时未签到的预约 |

### 开放时间与占用规则

楼栋维护常规开放时间，开放日历可以设置指定日期的例外。楼层、区域和座位继承上级空间的开放限制。维修、停用或上级关闭的座位不可预约。

新预约统一使用 `allday`，无须选择上午、下午或晚上。旧时段字段保留用于兼容历史记录。

| 规则 | 实际含义 |
| --- | --- |
| 一人一约 | 同一账号同时最多持有一笔有效预约，跨日期也受限制 |
| 一座一约 | 同一座位同一天最多存在一笔有效预约。释放后其他人可以继续使用 |
| 签到前取消 | 结束当前预约并触发候补分配 |
| 签到后暂离 | 保留座位，在期限内返回可恢复使用。暂离超时后释放 |
| 签到后签退 | 预约记为完成，释放座位。已签到记录不能直接取消 |
| 未签到超时 | 默认创建后 15 分钟未签到触发违约处理，期间每 5 分钟提醒。签到期限可配置 |

> **提前预约限制**　当前签到期限从创建预约时开始计算，候补自动转正也适用。今天预约明天的座位，可能在今天就被判为超时。正式开放跨日预约前，应统一扫码签到、代签到、提醒和处罚的时间基准。

### 两种候补如何排队

1. **单座候补**只接受选定日期的指定座位。**全局候补**接受该日期任意符合开放条件的座位。
2. 两类请求按入队时间统一排序，时间相同时按候补编号排序。重复提交同一有效请求保留原顺序，取消后再加入重新计时。
3. 有可分配座位时，系统依次匹配符合条件的请求。指定位置暂不可用的读者继续等待，不妨碍其他人使用其不接受的位置。
4. 匹配成功后，系统自动创建预约、回写分配结果、取消该用户的其他等待请求并发送通知，无须再次确认。已有有效预约的用户不能继续加入候补。

例如甲先候补 A1，乙随后加入全局候补，丙最后候补 B1。如果只有 B1 释放，乙获得 B1，甲仍保留等待 A1 的顺序，丙继续等待 B1。

### 多人同时操作时如何处理

普通请求按座位和用户加锁，释放和全局分配通过独占锁协调。在事务中核对占用和候补资格，避免后来者绕过已有队列。数据库通过两个组合唯一索引限制重复写入。

| 索引 | 字段 |
| --- | --- |
| `uk_seat_day_active` | `seat_id, reserve_date, active_flag` |
| `uk_user_active` | `user_id, active_flag` |

有效预约的 `active_flag` 为 1，结束后置为 `NULL`，以保留多条历史记录。新建预约与候补分配的核心代码见 [ReservationServiceImpl](backend/src/main/java/com/lib/service/impl/ReservationServiceImpl.java) 和 [OperationsServiceImpl](backend/src/main/java/com/lib/service/impl/OperationsServiceImpl.java)。

## 联调验收

建议使用两个独立浏览器会话，分别登录学生和教师账号。在开放时间内选择当天的可用座位，避免跨日规则影响结果。

| 步骤 | 操作 | 预期结果 |
| --- | --- | --- |
| 1 | 学生预约 A1 | 我的预约显示一笔待签到记录 |
| 2 | 教师选择已占用的 A1，加入单座候补 | 我的候补显示等待中 |
| 3 | 学生取消 A1 | 教师自动获得 A1，收到候补成功通知 |
| 4 | 教师扫码签到或由图书管理员核验后代签到 | 教师和管理员均可查看已签到状态 |
| 5 | 教师暂离、返回，再签退 | 状态依次变化，记录进入历史，座位释放或交给下一位候补者 |

验证全局候补排队时，应先确保目标日期没有其他可分配座位，否则全局候补可能立即成功。

## 已有数据库升级

先备份并在副本上验证。不要直接重跑整套初始化脚本，尤其不要在已有库上执行 `schema.sql`。

| 现有情况 | 处理方式 |
| --- | --- |
| 候补表缺少分配座位或预约编号 | 检查并执行 [waitlist-allocation.sql](backend/src/main/resources/db/waitlist-allocation.sql) |
| 缺少代签到、代签退授权 | 核对 [assisted-checkin.sql](backend/src/main/resources/db/assisted-checkin.sql) 和 [assisted-checkout.sql](backend/src/main/resources/db/assisted-checkout.sql) |
| 需要更新默认角色分工 | 先对照 [permission-policy.sql](backend/src/main/resources/db/permission-policy.sql)，该脚本会增加或收回部分权限 |
| 已有预约和候补表，需要升级全天唯一约束 | 核对重复记录后执行 [booking-concurrency.sql](backend/src/main/resources/db/booking-concurrency.sql) |

升级全天唯一约束前，以下查询应返回零行。若有结果，先核对预约人和签到事实，再处理冲突，避免直接删除历史数据。

```sql
SELECT seat_id, reserve_date, COUNT(*) AS active_count
FROM reservation
WHERE active_flag = 1
GROUP BY seat_id, reserve_date
HAVING COUNT(*) > 1;
```

## 开发与测试

### 代码导航

| 目录 | 内容 |
| --- | --- |
| [后端接口](backend/src/main/java/com/lib/controller) | 认证、用户、空间、预约、运营、公告和工单 |
| [服务接口](backend/src/main/java/com/lib/service) / [实现类](backend/src/main/java/com/lib/service/impl) | 业务校验、事务处理和定时任务 |
| [数据库脚本](backend/src/main/resources/db) | 建表、种子数据、权限策略及增量升级 |
| [后端测试](backend/src/test/java/com/lib) | 业务规则、角色权限、事务与并发测试 |
| [前端路由](frontend/src/router/modules) / [页面](frontend/src/views) / [接口封装](frontend/src/api) | 入口、交互和请求定义 |

### 常用接口

| 方法 | 路径 | 用途 |
| --- | --- | --- |
| POST | `/api/auth/login` | 登录 |
| GET | `/api/reservations/seat-map` | 按 `areaId` 和 `date` 查询座位图 |
| POST | `/api/reservations` | 提交预约 |
| GET | `/api/reservations/my-active` | 查询本人当前有效预约 |
| POST | `/api/reservations/{reservationId}/cancel` | 取消预约 |
| GET | `/api/reservations/records` | 按 `category` 分页查询，支持 ALL、PENDING、FULFILLED、CANCELLED、VIOLATION |
| GET | `/api/reservations/history` | 查询预约历史 |
| GET | `/api/operations/waitlist` | 查询本人候补 |
| POST | `/api/operations/{action}` | 候补、签到、暂离、返回及签退 |

联调时同时检查 HTTP 状态和响应中的 `code`、`message`、`data`。提交结果不确定时，先刷新本人预约和候补记录，再决定是否重试。

### 构建与验证

在各自目录执行下列命令。

```powershell
# backend：编译主代码和测试代码，不执行数据库测试
mvn test-compile

# frontend：检查类型并构建，产物位于 dist/
pnpm typecheck
pnpm build
```

**数据库测试必须隔离。** 部分测试会提交或清理数据。先准备独立临时库，将初始化脚本副本中的 `library_seat_booking` 全部替换为临时库名，再按新库顺序初始化。为测试终端设置 `SPRING_DATASOURCE_URL`、`SPRING_DATASOURCE_USERNAME` 和 `SPRING_DATASOURCE_PASSWORD`，确认连接指向临时库后，在 `backend` 下运行 `mvn test`。

[ReservationConcurrencyTest](backend/src/test/java/com/lib/ReservationConcurrencyTest.java) 仅在环境变量和实际连接均指向符合命名规则的库时运行。库名须为 `library_review_` 后接 12 位小写十六进制字符。可用 `mvn "-Dtest=ReservationConcurrencyTest" test` 单独运行，并检查报告中的跳过数量。

并发用例使用 12 个工作线程验证同座竞争、跨座换座、重复候补、释放交接和超时处理。该结果用于判断业务一致性，不能据此推算线上吞吐量。

## 部署前检查

- 更换默认账号密码，配置专用数据库账号和稳定的 JWT 密钥。不要提交本地凭据、数据库备份或真实用户数据。
- 配置 HTTPS、正式域名和 `/api` 反向代理。Vite 开发代理不会随前端静态文件一起部署。
- 限制跨域来源，关闭 SQL 参数调试输出，避免向普通用户返回其他预约人的用户名和内部异常详情。
- 静态座位码可以被转发。若需要严格核实现场到馆，应增加动态凭证或人工核验。
- 验证定时任务在重启后的处理结果，演练数据库恢复，并在预期高峰负载下测量响应时间和锁等待。
