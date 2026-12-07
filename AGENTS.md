# AGENTS.md · fun-campus

> 校园第二课堂平台：Spring Boot 3.5 模块化单体（Java）+ Vue 3 管理端 + uni-app 学生端。
> **本文件是 AI 代理与人类新人的操作手册，不是项目介绍。** 项目介绍见 [README.md](./README.md)。
> 本文件由 `agents` 门禁校验：引用的路径必须存在、章节必须齐全、每个模块必须有局部 `AGENTS.md`。

---

## 0. 30 秒上手

```powershell
$env:JAVA_HOME = 'F:\java21'          # 本机 JDK 21；Maven 在 F:\apache-maven-3.9.16
scripts\fc.ps1 doctor                 # 工具链/端口/服务自检（只读）
scripts\fc.ps1 verify                 # 门禁 + 编译 + 单测（提交前必跑）
scripts\fc.ps1 dev:backend            # 启动后端 :1024（后台任务方式运行）
scripts\fc.ps1 api:check              # 接口契约与运行中的服务比对
```

三条铁律：

1. **不猜命令**：只使用第 3 节的命令；本文件的章节与引用路径由 `agents` 门禁校验，CI 跑同一套 Node 门禁。
2. **不猜意图**：改结构、加依赖、改契约之前先读 [ADR 索引](./docs/adr/README.md)。
3. **闭环再交付**：没有跑过 `scripts\fc.ps1 check` 的改动不算完成（见第 7 节 DoD）。

---

## 1. 技术栈与版本

| 层 | 选型 | 版本 | 备注 |
|----|------|------|------|
| 运行时 | JDK | 21（本机 `F:\java21`） | `pom.xml` 编译 `source/target=17`，不要用 17 以下的语法特性 |
| 构建 | Maven | 3.9.16 | `.mvn/maven.config` 内含 Mockito 自附加参数，**不要删** |
| 后端框架 | Spring Boot | 3.5.4 | Web / Validation / Data Redis / Mail |
| ORM | MyBatis-Plus | 3.5.12 | `manager` 继承 `IService`，`dao` 继承 `BaseMapper` |
| 鉴权 | Sa-Token | 1.44.0 | 后台与门户两套登录态，`Authorization: Bearer` |
| 文档 | springdoc / Knife4j | 2.8.9 / 4.6.0 | `/v3/api-docs` 是契约源 |
| AI | Spring AI | 1.1.8 | OpenAI 兼容协议；DeepSeek 对话 + 百炼向量 |
| 数据库 | MySQL | 8.0（`fc_portal`） | 本机 3306，服务 `MySQL80` |
| 缓存 | Redis | 本机 6379 | Sa-Token 会话、缓存、限流、幂等键 |
| 管理端 | Vue + Vite + Ant Design Vue | 3.4.27 / 5.2 / 4.2.5 | Node 20.20.2，npm 10.8.2 |
| 学生端 | uni-app | 3.0.0-5020620260917001 | H5 / App / 微信小程序 |

---

## 2. 目录地图

| 路径 | 作用 | 读它的时机 |
|------|------|------------|
| `fun-campus-admin/` | **唯一启动模块**：`AdminApplication`、MVC 配置、拦截器、各环境 `application.yaml` | 改启动/拦截/跨模块装配 |
| `fun-campus-funcampus/` | 校园业务：活动、报名、订单、退款、签到、审核、评价、社团、学分、门户用户 | 改业务功能 |
| `fun-campus-system/` | 后台用户/角色/菜单/权限、后台登录、通知、消息、数据范围 | 改后台权限与通知 |
| `fun-campus-support-base/` | Redis、验证码、防重、接口加密、脱敏、字典、邮件、SmartJob | 改技术支撑能力 |
| `fun-campus-support-log/` | 操作日志、登录日志、变更日志、数据追踪 | 改审计 |
| `fun-campus-support-feature/` | 文件（本地/S3）、站内信、帮助文档、反馈、代码生成器 | 改文件与消息 |
| `fun-campus-support-pay/` | 支付编排、回调验签、退款、打款、账本、对账、熔断 | 改资金链路（高风险） |
| `fun-campus-support-pay-mock/` | Mock 渠道 + 收银台，仅 `pay.channel=mock` | 本地联调支付 |
| `fun-campus-support-ai/` | AI 助手、RAG、工具调用、SSE | 改 AI 功能 |
| `fun-campus-core/` | `ResponseDTO`、错误码、`GlobalExceptionHandler`、工具类、通用配置 | 改全局行为 |
| `smart-admin-web/` | Vue3 管理端（`src/api` / `src/views` / `src/components`） | 改管理端 |
| `fun-campus-app/` | uni-app 学生端（`src/pages` / `src/api`） | 改学生端 |
| `scripts/` | 唯一命令入口与工具链脚本 | 任何自动化动作 |
| `tools/checks/` | 门禁实现（Node，零依赖） | 改门禁/自查 |
| `docs/` | 架构、约定、契约、ADR | 动手前 |
| `schemas/openapi.json` | 接口契约快照（代码生成，禁止手改） | 改接口时同步 |
| `sql_script/mysql/fun-campus-merged.sql` | 初始化基线（冻结） | 建库时 |
| `sql_script/mysql/migrations/` | 增量迁移（唯一允许的表结构变更方式） | 改表时 |
| `.github/workflows/ci.yml` | CI 门禁 | 改流程 |
| `data/` | 本地上传/日志（不提交） | 排查运行时 |

更细的模块职责与依赖图见 [docs/architecture.md](./docs/architecture.md)；每个模块目录下另有局部 `AGENTS.md`。

---

## 3. 唯一命令入口

所有命令都从 `scripts/fc.ps1` 进入，**不要口口相传零散命令**。

| 命令 | 作用 | 前置条件 |
|------|------|----------|
| `scripts\fc.ps1 doctor` | 环境自检：JDK/Maven/Node/MySQL/Redis/端口 | 无 |
| `scripts\fc.ps1 check` | 全部门禁（离线，约 2s） | Node 20 |
| `scripts\fc.ps1 check -Live` | 门禁 + 与运行中的后端比对契约 | 后端已启动 |
| `scripts\fc.ps1 verify` | `check` + 编译 + 单测（不含集成测试） | 无 |
| `scripts\fc.ps1 test` | 后端全量测试（含集成测试） | MySQL + Redis |
| `scripts\fc.ps1 build` | 打包 `fun-campus-admin/target/*.jar` | 无 |
| `scripts\fc.ps1 api:update` | 重新导出 `schemas/openapi.json` | 后端已启动 |
| `scripts\fc.ps1 api:check` | 只跑契约检查（含 live 比对） | 见上 |
| `scripts\fc.ps1 static` | 静态分析：SpotBugs+find-sec-bugs / PMD+阿里 p3c（默认只出报告） | 本机 `.m2` 已缓存插件（首次需联网） |
| `scripts\fc.ps1 static -UpdateBaseline` | 收缩静态分析存量基线并提交 `config/static-analysis-baseline.json` | 见上 |
| `scripts\fc.ps1 dev:backend` | 启动后端 `:1024` | 已 `build` |
| `scripts\fc.ps1 dev:backend -SkipBuild` | 直接用已有 jar 启动 | 已有 jar |
| `scripts\fc.ps1 dev:redis` | 启动本机 Redis（后台任务） | 无 |
| `scripts\fc.ps1 lint:web` | 管理端 ESLint（零 error） | `smart-admin-web/node_modules` |
| `scripts\fc.ps1 format:web` | 管理端改动文件 Prettier 检查 | 同上 |
| `scripts\fc.ps1 build:web` | 管理端生产构建 | 需 `danger-full-access` |
| `scripts\fc.ps1 build:app` | 学生端 H5 构建 | 需 `danger-full-access` |
| `scripts\fc.ps1 hooks` | 安装提交信息钩子（`core.hooksPath`） | 无 |

**工程工具链**（仓库根 `npm` 脚本，不参与构建，详见 [ADR-0009](./docs/adr/20261130-0009-engineering-toolchain.md)）：

| 命令 | 作用 | 前置条件 |
|------|------|----------|
| `npm run pack:ai` | 把仓库压成单文件喂给 AI（Repomix） | 根 `node_modules` |
| `npm run pack:docs` | 只打包文档与 AGENTS.md | 同上 |
| `npm run diagram -- -i x.mmd -o x.svg` | Mermaid 渲染（`PUPPETEER_EXECUTABLE_PATH` 指向本机 Edge） | 需 `danger-full-access` |
| `npm run adr:new -- "标题"` | 新建 ADR，自动编号并更新索引 | Git Bash + `ADR_SLUG=<ascii-slug>` |
| `npm run adr:list` | 列出 ADR | Git Bash |
| `npm run adr:site` | 构建 ADR 静态站点到 `.log4brains/out` | 需 `danger-full-access` |

架构模型（Structurizr C4）见 [tools/structurizr/README.md](./tools/structurizr/README.md)；
Spec Kit 的 `/speckit-*` 技能装在 `.dsh/skills/`，随仓库分发，无需本地安装即对 DSH 生效。

**需要精确控制时**（例如只跑一个模块/一个测试类），用这些命令，不要自创：

```powershell
$env:JAVA_HOME = 'F:\java21'
$mvn = 'F:\apache-maven-3.9.16\bin\mvn.cmd'

# 单模块编译 + 其依赖
& $mvn -B -pl fun-campus-funcampus -am test -DskipTests=false
# 单个测试类
& $mvn -B -pl fun-campus-support-pay test '-Dtest=LedgerServiceTest' '-DfailIfNoTests=false'
# 只跑集成测试
& $mvn -B -pl fun-campus-admin -am test '-Dtest=*IntegrationTest' '-Dsurefire.failIfNoSpecifiedTests=false'
```

前端命令需要 `danger-full-access`（DSH 沙箱下 esbuild 会 `spawn EPERM`）：

```powershell
cd smart-admin-web; npm run lint; npm run build:prod
cd fun-campus-app; npm run build:h5
```

---

## 4. 模块边界

依赖只能自上而下：

```
admin → funcampus / system
funcampus → system, pay, ai, feature, log, base, core
system   → feature, log, base, core
pay      → feature, core
ai       → base
feature  → base
log      → base, core
base     → core
core     → (无)
```

三条硬规则（全部由 `scripts\fc.ps1 check` 的 `boundaries` 项强制）：

1. **pom 声明的模块依赖必须与 `tools/checks/boundaries.mjs` 的 `MATRIX` 完全一致**；
2. **支撑模块与 core 不允许出现 `com.akkkka.admin.` 引用**（不认识业务）；
3. **跨模块只调 `service` / `port`**，禁止直接注入对方的 `dao` / `manager`。

新增依赖的正确姿势：写 ADR → 改 `MATRIX` → 改 `pom.xml` → `fc check`。三步缺一即失败。

---

## 5. 编码约定

完整版见 [docs/conventions.md](./docs/conventions.md)，这里只列最容易违反的：

1. **分层**：`controller` 只做参数与返回，业务在 `service`，`@Transactional` 只标 service 的 public 方法。
2. **异常**：业务失败抛 `BusinessException` + `ErrorCode`；禁止空 `catch`、`printStackTrace()`、`System.out`。
3. **注入**：统一 `@Resource`；禁止字段 `@Autowired`；新类优先构造器注入。
4. **日志**：`@Slf4j` + 占位符；敏感字段（手机号/身份证/口令/token）必须脱敏。
5. **幂等**：报名、订单、支付回调、签到入口必须有唯一键 / 条件更新 / 幂等表之一。
6. **金额**：一律「分」的整数，字段以 `Fen` 结尾；禁止 `double`。
7. **缓存**：key 前缀 `funcampus:`，封装在 `*CacheManager`，必须设 TTL。
8. **契约**：改接口必须更新 `schemas/openapi.json`（`fc api:update`），否则 CI 失败。
9. **前端**：页面只 import `/@/api/`，禁止直接 `axios`；组件名多单词。
10. **测试**：关键路径（报名/订单/支付/退款/签到/审核）改动必须带测试；集成测试继承 `BaseIntegrationTest`。
11. **SQL**：只允许在 `sql_script/mysql/migrations/` 新增迁移，禁止改合并脚本。
12. **提交**：`type(scope): 中文摘要`，`fc hooks` 已安装时会被校验。

---

## 6. 禁区

以下操作会直接破坏门禁或线上安全，**不要做**（除非任务明确要求且已写 ADR）：

| 禁止 | 原因 / 正确做法 |
|------|------------------|
| 修改 `sql_script/mysql/fun-campus-merged.sql` | 它是冻结基线；改表请加 migration |
| 在 `pom.xml` 增加矩阵外的模块依赖 | 架构变更必须先 ADR + 改 `MATRIX` |
| 把生产口令写回 yaml | `pre/prod` 只能用 `${ENV_VAR}`；本地默认值仅限 `dev/test` |
| 提交 `data/`、`logs/`、`tmp/`、本地 jar | 已在 `.gitignore`，不要用 `git add -f` 绕过 |
| 删除或修改 `.mvn/maven.config` | 会导致 JDK 21 下 Mockito 初始化失败 |
| 编辑 `tools/checks/legacy-java.json` 来“消红” | 只能通过 `--update-legacy` **收缩**；新增违规必须改代码 |
| 手改 `schemas/openapi.json` | 它由代码生成；手改会被下一次导出覆盖并造成漂移 |
| 在 `smart-admin-web/src/views` 直接 `import axios` | 走 `/@/api/` 层 |
| 关闭/放宽门禁来让 PR 变绿 | 改门禁需要 ADR + review |
| 在测试中连生产库或写死真实数据 | 集成测试用 `BaseIntegrationTest` 并依赖事务回滚 |
| 把 AI 密钥写进配置文件 | 用 `FUN_CAMPUS_AI_CHAT_API_KEY` 等环境变量 |
| 一次性格式化整个仓库 | 单独 PR，避免掩盖业务改动 |

---

## 7. 完成定义（DoD）

一个改动只有同时满足以下条件才算完成：

```powershell
scripts\fc.ps1 check                 # 1. 门禁全绿
scripts\fc.ps1 test                  # 2. 相关测试通过（至少 -pl <module> -am）
scripts\fc.ps1 build                 # 3. 能打包（后端改动）
scripts\fc.ps1 dev:backend           # 4. 能启动，/v3/api-docs 返回 200
scripts\fc.ps1 api:check             # 5. 契约无漂移（改过接口则先 api:update）
```

附加条件：

- 改接口 → `schemas/openapi.json` 已更新并随代码提交；
- 改表 → `sql_script/mysql/migrations/` 有新文件，含 rollback 说明；
- 改结构/依赖/门禁 → 有 ADR，且 `docs/architecture.md` / `docs/quality-gates.md` 已同步；
- 前端改动 → `npm run lint` 零 error、`npm run build:prod` 通过；
- 提交信息符合 `type(scope): 摘要`，PR 描述回答四问（改了什么/为什么/怎么验证/风险与回滚）。

---

## 8. 门禁与故障处理

| 门禁 | 命令 | 红灯时先看 |
|------|------|------------|
| `agents` | `node tools/checks/all.mjs --only=agents` | 章节名、引用的路径、模块 `AGENTS.md` |
| `boundaries` | `--only=boundaries` | pom 与 `MATRIX` 是否一致、是否跨模块 import |
| `java` | `--only=java` | 规则 id；老文件只在 `legacy-java.json` 里豁免 |
| `docs` | `--only=docs` | ADR 编号/章节/索引、相对链接 |
| `contract` | `--only=contract` | `fc api:update` 后重跑；确认后端是本次代码 |
| `sql` | `--only=sql` | 迁移命名与头部注释 |
| `secrets` | `--only=secrets` | 把明文改成 `${ENV}` |
| `commits` | `--only=commits --range=origin/develop..HEAD` | 改写提交信息 |

常见故障（本机特有，已在 `docs/DSH开发环境工具链.md` 详述）：

1. **Mockito 报 `Could not initialize plugin: MockMaker`** → `.mvn/maven.config` 被删或参数被覆盖。
2. **启动日志写 `\home\logs` 报拒绝访问** → 启动必须带 `--localPath=<工作区>/data`（`fc dev:backend` 已处理）。
3. **集成测试整批 context 失败** → 先确认 MySQL 3306、Redis 6379 在线（`fc doctor`）。
4. **学生端 H5 构建 `Access is denied`** → 把 `$env:TEMP`/`$env:TMP` 指到工作区内临时目录。
5. **管理端 `spawn EPERM`** → 前端命令需要 `danger-full-access`。
6. **AI 模块未配 key** → 正常降级启动，不要为了“跑起来”改配置。
7. **Maven 下载依赖失败** → 本机 `.m2` 与网络受限，只能用已缓存依赖；不要把新插件绑进**默认构建**
   （静态分析走 opt-in profile，见 [ADR-0008](./docs/adr/20261130-0008-semantic-analysis-in-ci.md)）。
8. **`package` 报 `Unable to rename ...jar`** → 后端正在运行并锁住了 jar；先停掉 `:1024` 上的进程再打包（`fc build` 会提前报错）。
9. **启动后定时任务每分钟刷「支付渠道不可用：微信」** → 开发库里历史订单的渠道与 `pay.channel=mock` 不匹配，属于预期降级（任务会跳过该单），不影响功能，不要为此改支付代码。
