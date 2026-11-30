# 接口契约

> 接口不是“口头约定”，是一份可 diff、可回滚的机器文件：[`schemas/openapi.json`](../schemas/openapi.json)。
> 本文件说明它怎么产生、怎么改、什么算破坏性变更。

## 1. 事实来源

- 后端注解（springdoc `@Operation`/`@Schema`/`@Parameter`）→ `/v3/api-docs` → `schemas/openapi.json`。
- 快照经过归一化：对象键排序、去掉 `servers`，保证同样的代码产生逐字节相同的文件，便于 diff。
- 当前规模：**321 个 path / 321 个接口**（2026-11-30 导出）。

## 2. 改动流程（必须严格执行）

```powershell
# 1. 改代码（controller / form / vo / 枚举）
# 2. 启动后端
scripts\fc.ps1 dev:backend
# 3. 重新导出快照
scripts\fc.ps1 api:update
# 4. 看 diff，确认只包含本次改动的接口
git diff -- schemas/openapi.json
# 5. 门禁 + 提交
scripts\fc.ps1 check -Live
git add schemas/openapi.json && git commit
```

CI 的 `backend` job 里有一个测试会重新生成快照并与仓库文件比对（`ApiContractSnapshotTest`），
**快照没跟着代码走 = 构建失败**。这是「人定契约、AI 填实现」的落点：AI 改实现时类型/字段漂移会当场红灯。

## 3. 什么算破坏性变更

| 变更 | 兼容性 | 要求 |
|------|--------|------|
| 新增接口 | 兼容 | 更新快照即可 |
| 新增**可选**请求字段 / 响应字段 | 兼容 | 更新快照；前端可渐进使用 |
| 新增必填请求字段 | **破坏** | 给默认值，或先加可选字段双读，下一版再收紧 |
| 删除 / 重命名字段、改类型、改枚举值 | **破坏** | 写 ADR，前后端同一版本发布；必要时保留旧字段一个版本 |
| 删除接口 | **破坏** | 写 ADR + 确认无前端引用（`grep` 前端 api 层） |
| 修改错误码含义 | **破坏** | 新增错误码，不复用旧码 |

破坏性变更没有 `/v1` 版本前缀可兜底（见 [架构-技术债](./architecture.md#10-已知技术债诚实清单)），
所以必须靠「先双写、再切读、最后删」的节奏，以及 [feature flag 式的配置开关]（如 `pay.channel`）。

## 4. 统一约定

### 4.1 路径

| 前缀 | 使用者 | 鉴权 |
|------|--------|------|
| `/backend/**` | 管理端（`smart-admin-web`） | 后台用户 Sa-Token，`AdminInterceptor` |
| `/portal/**` | 学生端（`fun-campus-app`） | 门户用户 Sa-Token |
| `/portal/payment/**` | 支付渠道回调 | 渠道验签（不走登录态） |
| `/v3/api-docs`、`/doc.html`、`/actuator/health` | 文档与探活 | 白名单 |

### 4.2 响应体

```json
{ "code": 0, "level": null, "msg": "操作成功", "ok": true, "data": {}, "dataType": 1 }
```

- `code=0` 成功；非 0 时 `msg` 可直接展示给用户（前端统一拦截器处理）。
- HTTP 状态码通常为 200；只有框架级错误（404/500）才走非 200。
- 分页数据固定 `PageResult`：`{ pageNum, pageSize, total, list }`。

### 4.3 认证

`Authorization: Bearer <token>`（Sa-Token，`sa-token.token-name=Authorization`）。
后台与门户是两套登录态，token 不通用。

### 4.4 时间与金额

- 时间：`GMT+8`，`yyyy-MM-dd HH:mm:ss`。
- 金额：整数「分」，字段名以 `Fen` 结尾（`priceFen` / `amountFen`）。

## 5. 前端如何消费

- 管理端：`smart-admin-web/src/api/**` 手写请求函数（按 `business/support/system` 分目录）；
  页面只 import api 模块，禁止直接 `axios`（`boundaries` 门禁会拦）。
- 学生端：`fun-campus-app/src/api/**`。
- 后续计划：从 `schemas/openapi.json` 生成 TS 类型与请求桩，减少手写 DTO 漂移（见 ADR-0002 的退出条件）。

## 6. 契约相关的命令

```powershell
scripts\fc.ps1 api:update     # 重新生成快照
scripts\fc.ps1 check -Live    # 与运行中的服务比对
scripts\fc.ps1 api:check      # 只跑契约检查
```
