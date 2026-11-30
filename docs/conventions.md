# 编码约定

> 规则只写两种：**能被门禁拦住**的，和**必须人判断但影响很大**的（标「人工」）。
> 两者都要求 30 秒内可验证；写不进检查、也没人愿意读的规则，不进这份文档。
>
> 门禁 id 对应 `node tools/checks/all.mjs` 的输出，命令见 [门禁清单](./quality-gates.md)。

## 1. 分层与命名

| 约定 | 门禁 |
|------|------|
| 包路径必须与目录一致（`package com.a.b` ↔ `src/main/java/com/a/b`） | `java/package-path` |
| 业务子域固定五层：`controller / service / manager / dao / domain` | 人工（review） |
| `controller` 包下的类必须以 `Controller` 结尾并标注 `@RestController` | `java/controller-*` |
| 入参对象叫 `XxxForm` / `XxxQueryForm`，出参叫 `XxxVO`，持久化对象叫 `XxxEntity`，转换器叫 `XxxConverter` | 人工 |
| 校验逻辑抽 `XxxValidator`，不写进 controller | 人工 |
| 禁止跨模块访问对方 `dao/manager`，只能调 `service` 或 `port` | 人工（模块边界门禁兜底） |

## 2. 异常与错误码

- 业务失败一律抛 `BusinessException`，携带 `UserErrorCode` / `SystemErrorCode` 中已登记的码；
  错误码在 `fun-campus-core/.../common/code` 分段登记，禁止随手写魔法数字。
- 禁止空 `catch`、禁止 `printStackTrace()`、禁止 `System.out/err`、禁止吞异常。
  降级分支必须：记录 `log.warn/error` + 返回明确的降级值。
- 所有未捕获异常由 `GlobalExceptionHandler` 兜底 → `ResponseDTO`，业务代码不要再包一层 try/catch 只为了返回 error。

| 约定 | 门禁 |
|------|------|
| 无空 catch / printStackTrace / System.out | `java/no-empty-catch`、`java/no-print-stack-trace`、`java/no-system-out` |
| 无通配符 import | `java/no-wildcard-import` |
| 新增错误码必须落到 `ErrorCode` 枚举 | 人工 |

## 3. 依赖注入

- 统一 `@Resource`（字段或构造器均可）；**禁止 `@Autowired`**。
- 新写的类优先构造器注入 + `final` 字段；Spring 管理之外的 `new` 只允许纯工具/值对象。

| 约定 | 门禁 |
|------|------|
| 无字段 `@Autowired` | `java/no-field-autowired` |

## 4. 日志

- 用 `@Slf4j` + 占位符：`log.info("order {} paid, amount={}", orderNo, fen)`；禁止字符串拼接。
- 禁止输出密码、token、身份证、手机号明文；需要定位时用
  `SmartDataMaskingUtil`（`fun-campus-support-base/.../datamasking`）。
- 异常日志必须带异常对象：`log.error("xxx failed, id={}", id, e)`。

| 约定 | 门禁 |
|------|------|
| 无 `System.out`、无 `printStackTrace` | 同上 |
| 敏感字段脱敏 | 人工 |

## 5. 事务、并发与金额

- `@Transactional` 只标在 **service 的 public 方法**；同类自调用不生效，跨模块调用也不传递。
- 支付回调、签到、报名等入口必须**幂等**：唯一键 / 条件更新（CAS）/ 幂等表，三者至少有一个。
- 红包、库存、名额一律 `UPDATE ... WHERE 条件` 而不是先查后改。
- 金额用「分」的整数（`long` / `Integer`），禁止 `double`/`float`。
- Redis 写入不随数据库事务回滚：凡是依赖 Redis 的状态，必须有定时任务或读取时自愈。

| 约定 | 门禁 |
|------|------|
| 金额出现 `double` | 人工（review 重点） |
| 回调幂等 | 人工 + 集成测试 |

## 6. 缓存

- key 统一 `funcampus:<域>:<用途>`（如 `funcampus:today_critical_activities`）。
- 读写封装在 `*CacheManager` / `RedisService`，不在 controller 里直接操作 `RedisTemplate`。
- 必须设 TTL；缓存不可用时要能降级到数据库。

| 约定 | 门禁 |
|------|------|
| 直接注入 `RedisTemplate` 到 controller | 人工 |
| key 前缀 | 人工 |

## 7. 接口与契约

- 后端接口的**机器可读事实来源**是 [`schemas/openapi.json`](../schemas/openapi.json)，
  由 `fc api:update` 从运行中的 `/v3/api-docs` 生成并提交。
- 改路径、改请求/响应字段、改枚举值，都必须更新快照；CI 会比对，未更新即失败。
- 统一响应体 `ResponseDTO`：`code / level / msg / ok / data / dataType`；`code=0` 表示成功（HTTP 通常仍为 200）。
- 分页统一 `PageResult`（`pageNum / pageSize / total / list`）。
- 前端只能通过 `/@/api/` 调用后端；页面里禁止直接 `import axios`。

| 约定 | 门禁 |
|------|------|
| 契约快照与代码一致 | `contract`（`fc check --live` / `fc api:check`） |
| 页面不直连 axios；api 层不依赖 views | `boundaries` |

## 8. 前端

- 命名：组件文件 kebab-case（`activity-form.vue`），组件名多单词；`index.vue` 例外。
- 统一走 `/@/api/`、`/@/store/`、`/@/components/` 三层，禁止跨页面 import。
- 新代码必须通过 ESLint（`npm run lint`）与 Prettier。
- 学生端（uni-app）没有安装 ESLint，门禁为 `npm run build:h5` 构建通过 + 人工 review。

| 约定 | 门禁 |
|------|------|
| ESLint 零 error | `smart-admin-web: npm run lint` |
| 改动文件格式 | `smart-admin-web: npm run format:check`（只查改动文件） |
| 构建可用 | `npm run build:prod` / `npm run build:h5` |

## 9. 测试

- 单测：纯 Mockito，不连库；业务规则必须能被 service 单测覆盖。
- 集成测试：继承 `BaseIntegrationTest`（`@SpringBootTest` + `@Transactional` 回滚），
  需要 MySQL 与 Redis 在线；不要在测试里写死生产数据。
- 新增/修改关键路径（报名、订单、支付回调、退款、签到、审核）必须补测试；覆盖率不追数字。
- 测试名用中文描述场景（项目现状），断言必须能失败（禁止只断言不抛异常）。

| 约定 | 门禁 |
|------|------|
| 单测 + 集成测试通过 | `fc test` / CI `backend` job |
| AGENTS.md 里的命令真实可跑 | `agents` + CI `verify-agents` |

## 10. 提交与 PR

- 提交信息遵循 Conventional Commits：`type(scope): 中文摘要`，type ∈ feat/fix/docs/style/refactor/perf/test/build/ci/chore/revert。
- 一个 PR 只做一件事；AI 生成的分支必须小（建议 ≤ 400 行 diff）。
- PR 模板四问必答：改了什么 / 为什么 / 怎么验证 / 风险与回滚。
- 关键目录（支付、SQL、配置、门禁本身）需要人 review（`.github/CODEOWNERS`）。

| 约定 | 门禁 |
|------|------|
| 提交信息格式 | `commits`（CI 对 PR 范围执行） |
| PR 四问 | 人工 + 模板 |

## 11. 文档

- 满足任一条件必须写 ADR：新增模块依赖、换技术选型、改数据库策略、改质量门禁、删除/重命名公开 API。
- 改架构/流程必须同步 `docs/architecture.md`；改门禁必须同步 `docs/quality-gates.md`。
- ADR 一旦「已接受」不重写历史；被推翻时新建一条并标注「已取代」。

| 约定 | 门禁 |
|------|------|
| ADR 编号连续、结构完整、索引同步 | `docs` |
| 文档相对链接有效 | `docs` |

## 12. 数据变更

- 初始化只用 `sql_script/mysql/fun-campus-merged.sql`；**此后禁止直接改它**。
- 任何表结构/索引/数据订正 → `sql_script/mysql/migrations/NNNN-*.sql`，带 `-- migration / author / date / rollback` 头。
- 删列/删表必须 expand/contract：先加新列双写 → 切读 → 再删旧列；破坏性语句需要 `-- destructive-approved` 与人工复核。

| 约定 | 门禁 |
|------|------|
| 迁移文件命名与头部 | `sql` |
| 合并脚本被改却无迁移文件 | CI `sql-guard` 步骤 |
