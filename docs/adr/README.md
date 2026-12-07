# ADR 索引

架构决策记录（ADR）：一条记录只讲**一个决策**，写清楚背景、选择、代价。
「为什么不用 X」比「我们用了 Y」更重要——它阻止 AI 与新人把已否决的方案再提一遍。

## 文件命名

`YYYYMMDD-NNNN-kebab-case.md`，双前缀各有分工：

- `YYYYMMDD`：创建日期，供 [log4brains](https://log4brains.github.io/) 排序与生成站点；
- `NNNN`：决策序号，从 0001 连续递增，供人阅读与门禁校验决策脉络。

新建请用 `npm run adr:new -- "标题"`（内部是 `tools/adr-tools` 的 `adr new`，已适配本仓库命名与索引）。
编号不连续、缺少 `## 状态 / ## 背景 / ## 决策 / ## 后果`、未被本索引收录，都会被 `node tools/checks/all.mjs --only=docs` 判红。

中文标题无法自动派生 ASCII slug，请显式给出：

```powershell
$env:ADR_SLUG = 'payment-idempotency'; npm run adr:new -- "支付幂等改造"
```

不传 `ADR_SLUG` 时兜底为 `adr-<编号>`。标题请避免 `|` 和 `/`（会破坏索引表与链接）。

被推翻时新建一条，旧记录状态改为「已取代」。

## 索引

| 编号 | 决策 | 状态 |
|------|------|------|
| [0001](./20261130-0001-modular-monolith.md) | 模块化单体 + Maven 多模块，依赖矩阵即架构 | 已接受 |
| [0002](./20261130-0002-contract-first-openapi.md) | 契约先行：OpenAPI 快照作为接口事实来源 | 已接受 |
| [0003](./20261130-0003-payment-channel-spi.md) | 支付渠道 SPI + 独立 Mock 模块 | 已接受 |
| [0004](./20261130-0004-offline-quality-gates.md) | 门禁用自研 Node 检查（离线约束下的取舍） | 已接受 |
| [0005](./20261130-0005-db-migration.md) | 数据库：合并脚本为基线，新增迁移文件 | 已接受 |
| [0006](./20261130-0006-ai-operable-engineering.md) | 为 AI 代理而工程化：单一入口 / 分层 AGENTS / 机械门禁 | 已接受 |
| [0007](./20261130-0007-secrets-as-env.md) | 生产配置凭据环境变量化 | 已接受 |
| [0008](./20261130-0008-semantic-analysis-in-ci.md) | 语义分析下沉 CI，本地门禁保持零依赖 | 已接受 |

| [0009](./20261130-0009-engineering-toolchain.md) | 工程工具链：Repomix / Mermaid / Structurizr / log4brains / adr-tools / Spec Kit | 已接受 |

<!-- adr-index-end -->

## 什么时候必须写 ADR

- 新增/删除模块依赖，或改变依赖方向；
- 更换框架、数据库、消息队列、模型供应商；
- 改变数据库迁移/发布/回滚策略；
- 删除或重命名已发布的 API、错误码；
- 修改质量门禁本身（增加/放宽/关闭检查）；
- 引入新的“约定”，但暂时无法写成检查。

## 模板

模板见 [`templates/template.md`](./templates/template.md)，`adr new` 会自动套用：

```markdown
# ADR-NNNN：标题

## 状态

提议 / 已接受 / 已废弃 / 已取代（YYYY-MM-DD）

## 背景

问题是什么，有哪些候选方案，各自的代价。

## 决策

选了哪个，具体怎么做，由什么门禁/流程保证。

## 后果

好处、代价、何时重新考虑（退出条件）。
```
