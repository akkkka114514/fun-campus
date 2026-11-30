# 架构说明

> 本文件描述**系统现在是什么样**，不是设想。改结构时同步更新本文件，并新增一条 [ADR](./adr/README.md)。
> 读者：接手项目的 AI 代理与新人。看完应能回答三个问题：代码在哪、为什么这样分、哪些地方不能动。
>
> 相关：[AGENTS.md](../AGENTS.md) · [编码约定](./conventions.md) · [接口契约](./contracts.md) · [门禁清单](./quality-gates.md)

## 1. 一张图

```mermaid
flowchart TB
    subgraph Clients["客户端"]
        WEB["smart-admin-web<br/>Vue 3 管理端"]
        APP["fun-campus-app<br/>uni-app 学生端"]
    end

    subgraph Backend["Spring Boot 3.5 单体（:1024）"]
        ADMIN["fun-campus-admin<br/>启动 / 拦截器 / Web 配置"]
        SYS["fun-campus-system<br/>后台用户 / 角色 / 菜单 / 登录"]
        FUNC["fun-campus-funcampus<br/>活动 / 报名 / 订单 / 签到 / 审核 / 社团"]
        PAY["fun-campus-support-pay<br/>支付编排 / 账本 / 对账 / 打款"]
        MOCK["fun-campus-support-pay-mock<br/>Mock 渠道 + 收银台"]
        AI["fun-campus-support-ai<br/>AI 助手 / RAG / 工具调用"]
        FEAT["fun-campus-support-feature<br/>文件 / 站内信 / 帮助文档"]
        LOG["fun-campus-support-log<br/>操作 / 登录 / 变更审计"]
        BASE["fun-campus-support-base<br/>Redis / 验证码 / 定时任务 / 防重"]
        CORE["fun-campus-core<br/>响应体 / 错误码 / 异常 / 工具"]
    end

    subgraph Infra["基础设施"]
        DB[("MySQL 8<br/>fc_portal")]
        REDIS[("Redis<br/>会话 / 缓存 / 名单")]
        FS["本地磁盘 或 MinIO(S3)"]
        LLM["DeepSeek 对话<br/>百炼向量"]
        MAIL["SMTP"]
    end

    WEB --> ADMIN
    APP --> ADMIN
    ADMIN --> SYS
    ADMIN --> FUNC
    FUNC --> SYS
    FUNC --> PAY
    FUNC --> AI
    PAY --> FEAT
    PAY -.->|pay.channel=mock| MOCK
    ADMIN --> LOG
    ADMIN --> FEAT
    ADMIN --> BASE
    ADMIN --> CORE
    FUNC --> BASE
    SYS --> BASE
    BASE --> CORE
    FEAT --> BASE
    PAY --> CORE
    AI --> BASE
    LOG --> BASE
    ADMIN --> DB
    FUNC --> DB
    SYS --> DB
    PAY --> DB
    BASE --> REDIS
    FUNC --> REDIS
    FEAT --> FS
    AI --> LLM
    FEAT --> MAIL
```

箭头代表 Maven 依赖，由 [`tools/checks/boundaries.mjs`](../tools/checks/boundaries.mjs) 机械校验；
**图与矩阵不一致时以矩阵为准**，两者必须同时改。

## 2. 模块职责

| 模块 | 职责 | 关键包 | 不负责 |
|------|------|--------|--------|
| `fun-campus-core` | 与业务无关的地基：`ResponseDTO`、`ErrorCode`、`BusinessException`、`GlobalExceptionHandler`、分页、工具类 | `com.akkkka.common`、`com.akkkka.handler`、`com.akkkka.config` | 任何业务表、任何 Spring Web 业务接口 |
| `fun-campus-support-base` | 技术支撑：Redis/Cache、验证码、防重复提交、接口加密、数据脱敏、字典、邮件、SmartJob、热加载 | `com.akkkka.module.support.*` | 具体业务语义 |
| `fun-campus-support-log` | 操作日志、登录日志、变更日志、数据追踪（切面 + 查询） | `com.akkkka.module.support.{operatelog,loginlog,changelog,datatracer}` | 业务状态变更本身 |
| `fun-campus-support-feature` | 文件存储（本地/S3）、站内信、帮助文档、反馈、代码生成器 | `com.akkkka.module.support.{file,message,helpdoc,feedback,codegenerator,table}` | 报名/支付等业务规则 |
| `fun-campus-support-pay` | 支付编排：预支付、回调受理与验签、退款、打款、账本、对账、渠道熔断；对业务只暴露 `port` | `com.akkkka.module.support.pay.{service,channel,port,job}` | 订单业务状态（由 funcampus 通过 `PaymentBusinessPort` 反向回调） |
| `fun-campus-support-pay-mock` | Mock 第三方渠道：签名、异步回调投递、收银台页面；仅 `pay.channel=mock` 时生效 | `com.akkkka.module.support.pay.channel`（mock 实现） | 真实渠道协议 |
| `fun-campus-support-ai` | Spring AI 双模型（对话 + 向量）、RAG 检索、工具调用、SSE 流式输出；无密钥自动降级 | `com.akkkka.module.support.ai.*` | 直接查业务库（只能通过 `ActivityQueryPort`） |
| `fun-campus-system` | 后台用户/角色/菜单/权限、后台登录、通知、消息、数据范围 | `com.akkkka.admin.module.system.*` | 学生端（门户）用户与活动业务 |
| `fun-campus-funcampus` | 校园业务：活动、排期、报名、订单、退款、签到、审核、评价、社团、学分、门户用户 | `com.akkkka.admin.module.business.funcampus.*` | 底层技术能力（一律走 support） |
| `fun-campus-admin` | 唯一启动模块：`AdminApplication`、MVC 配置、后台/门户拦截器、跨模块装配 | `com.akkkka.admin.{config,interceptor}` | 业务实现 |

### 2.1 业务模块内部的标准分层

以 `fun-campus-funcampus` 为例，每个业务子域（如 `activityOrder`）内部固定五层，
**新代码照抄这个形状**：

```
activityOrder/
├── controller/   只做入参校验、调用 service、返回 VO；不写业务、不开事务
├── service/      业务规则、事务边界（@Transactional 只在这一层）、幂等
├── manager/      MyBatis-Plus IService 封装；只做数据访问组合，不判业务
├── dao/          Mapper 接口（继承 BaseMapper / 自定义 SQL）
├── domain/       entity / form / vo / converter，禁止跨层复用
├── constant/     枚举与常量
├── job/          定时任务入口（委托 service）
└── port/         对外/对内的端口实现（如支付回调、AI 查询）
```

`service` 里如果校验逻辑超过一屏，拆成 `XxxValidator`（项目里已有大量这种类），不要塞进 controller。

## 3. 依赖规则（三条，全部机器强制）

1. **只能向下依赖**：`admin → funcampus/system → pay/ai/feature/log → base → core`，反向依赖即为架构违规。
2. **支撑模块不认识业务**：`support-*` 与 `core` 里不允许出现 `com.akkkka.admin.`（业务/后台）引用。
3. **新增一条依赖 = 一次架构决策**：先在 `docs/adr/` 写 ADR，再改
   [`tools/checks/boundaries.mjs`](../tools/checks/boundaries.mjs) 的 `MATRIX`，最后改 `pom.xml`。
   三者缺一，`fc check` 会失败。

允许的完整矩阵见 `boundaries.mjs` 的 `MATRIX` 常量（那才是唯一事实来源）。

## 4. 一次请求怎么走

1. Tomcat `:1024`（测试 profile 为 `:11024`）接收请求。
2. `RequestLogInterceptor` 记录请求耗时与基础信息（排除 swagger / actuator）。
3. `AdminInterceptor` 做登录态与权限校验（Sa-Token；后台用户与门户用户两套身份）。
4. `Controller` 绑定 `Form`、`@Valid` 校验、调用 `Service`，返回 `ResponseDTO<VO>`。
5. `Service` 内完成业务规则与事务；跨模块只调对方 `Service`/`port`，**不直接查对方 Mapper**。
6. `Manager`/`Dao` 访问 MySQL；缓存走 `RedisService`/各 `*CacheManager`；文件走 `FileService`。
7. 任何异常由 [`GlobalExceptionHandler`](../fun-campus-core/src/main/java/com/akkkka/handler/GlobalExceptionHandler.java)
   统一转成 `ResponseDTO`（HTTP 通常仍是 200，用 `code` 区分；这是前端契约的一部分）。
8. 日志：log4j2 按天滚动到 `project.log-directory`。

## 5. 关键链路：付费报名

```mermaid
sequenceDiagram
    autonumber
    participant U as 学生端
    participant C as ActivityOrderController
    participant OS as ActivityOrderService
    participant PS as PaymentService
    participant CH as PaymentChannel(mock)
    participant CB as PaymentCallbackController
    participant PB as PaymentBusinessPortImpl

    U->>C: 创建订单
    C->>OS: createOrder
    OS->>OS: 校验活动/名额，CAS 扣减 + 唯一键防重
    OS->>PS: prepay(orderNo, amount, payee)
    PS->>CH: 渠道下单
    CH-->>U: 收银台 / 二维码
    U->>CB: 渠道异步回调
    CB->>PS: 验签 + 幂等受理
    PS->>PB: 支付成功回调（port）
    PB->>OS: 标记已支付 + 报名生效
    OS->>U: 站内信/通知
```

要点（改动这条链路前必须读）：

- **幂等**：回调按 `(channel, out_trade_no)` 唯一键去重；订单状态迁移用条件更新（CAS），不靠分布式锁。
- **对账**：`LedgerReconJob` 定时拉渠道账单补账；手工补单入口在 `LedgerAdminController`。
- **降级**：`ChannelCallGuard` + `ChannelCircuitBreaker` 保护出站调用；mock 渠道可整体替换为真实模块。
- **金额**：一律用「分」的整数（`priceFen` / `amountFen`），禁止 double。

## 6. 数据与缓存

- **单库** `fc_portal`（MySQL 8），无分库分表；表使用逻辑删除 `deleted_flag`，时间字段按 `GMT+8`。
- 初始化脚本：[`sql_script/mysql/fun-campus-merged.sql`](../sql_script/mysql/fun-campus-merged.sql)。
  增量变更走 [`sql_script/mysql/migrations/`](../sql_script/mysql/migrations/README.md)。
- Redis 用途：Sa-Token 会话、验证码、登录/接口限流、首页活动缓存（版本号失效）、
  「当天关键活动名单」（`funcampus:today_critical_activities`）、回调幂等键。
  **Redis 写入不参与数据库事务**，涉及一致性的地方必须能自愈（定时任务重建）。
- 文件：`file.storage.mode=local|cloud`，云端为 S3 兼容（MinIO/OSS），前端直传用预签名 URL。

## 7. 定时任务与异步

- `smart.job.enabled=false` 可在测试/本地关闭调度（Bean 仍注册，可手动 `run()`）。
- 现有任务：`ActivityStatusScanJob`（扫描当天关键活动）、`ActivityStatusUpdateJob`（状态推进）、
  `ActivityOrderTimeoutJob`（超时关单）、`LedgerReconJob`、`PayoutSettleJob`。
- 任务只做「调度 + 分页遍历」，业务判定必须在 service 里，可被单测直接调用。

## 8. 外部集成与扩展点

| 扩展点 | 接口 | 替换方式 |
|--------|------|----------|
| 支付渠道 | `PaymentChannel` | 新增模块实现 SPI，`pay.channel=<name>` 选择；核心模块无感 |
| 业务回调 | `PaymentBusinessPort` / `PaymentOrderPort` / `PaymentRefundPort` | 由 `funcampus` 实现，支付模块只依赖端口 |
| AI 模型 | Spring AI `ChatModel` / `EmbeddingModel` | `AiModelConfig` 手工装配两套 base-url；未配 key 时降级 |
| 文件存储 | `FileStorageService`（local/cloud） | 改 `file.storage.mode` |
| 学生端 | uni-app | 通过同一套 HTTP API，无独立后端 |

## 9. 配置与环境

| profile | 端口 | 数据源 | 用途 |
|---------|------|--------|------|
| `dev`（默认） | 1024 | `127.0.0.1:3306/fc_portal`（root，本地默认口令） | 本地开发 |
| `test` | 11024 | 同库，`p6spy` 打印 SQL | 集成测试 |
| `pre` / `prod` | 1024 | **凭据必须来自环境变量**（`DB_USERNAME`/`DB_PASSWORD`/`MAIL_PASSWORD` 等） | 部署 |

- 通用配置在 `fun-campus-core/src/main/resources/<profile>/sa-base.yaml`；
  应用级配置在 `fun-campus-admin/src/main/resources/<profile>/application.yaml`。
- 日志目录 `${localPath:/home}/logs/...`：Windows 下启动必须传 `--localPath=<工作区>/data`。
- AI 密钥：`FUN_CAMPUS_AI_CHAT_API_KEY` / `FUN_CAMPUS_AI_EMBEDDING_API_KEY`，缺失时功能降级但应用照常启动。

## 10. 已知技术债（诚实清单）

| 债务 | 影响 | 计划 / 约束 |
|------|------|-------------|
| `core` 与 `support-base` 共享包根 `com.akkkka.common` / `com.akkkka.module.support` | 包名无法唯一映射模块，只能靠 pom 依赖与规则兜底 | 新增类按「归属模块优先」放；不新增跨模块 split package |
| 历史 Java 文件的通配符 import、`System.out`、`printStackTrace`、字段 `@Autowired` | 风格不一致 | 2026-11-30 已完成存量改造：109 个文件全部整改，`legacy-java.json` 清零；此后新代码零违规 |
| 前端未从 OpenAPI 生成类型，DTO 靠手写 | 前后端字段漂移只能靠测试发现 | 契约快照已强制；生成 TS 类型列入 roadmap |
| 管理端 146 个文件未过 Prettier | 格式门禁只能对改动文件生效（ratchet） | 新代码必须格式化；集中整理单独一个 PR |
| 无 API 版本前缀（`/v1`） | 破坏性变更只能靠快照 + 灰度 | 约定：删除/改名字段必须在 ADR 记录并先做前后端双写 |
| 单库、无读写分离 | 压测上限受单机限制 | 当前非目标 |

## 11. 决策记录

所有「为什么不用 X」都写在 [ADR 索引](./adr/README.md)。改架构前先读一遍，避免把已否决的方案再提一次。
