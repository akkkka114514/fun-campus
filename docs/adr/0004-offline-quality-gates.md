# ADR-0004：门禁用自研 Node 检查，而不是 Spotless / Checkstyle / ArchUnit

## 状态

已接受（2026-11-30）；当构建机可稳定访问 Maven Central 后重新评估

## 背景

目标是把「约定」变成机器检查。Java 生态的常规答案是 Spotless/Checkstyle/ArchUnit/Enforcer，
前端是 ESLint/Prettier，提交信息是 commitlint。但当前开发与 CI 环境有硬约束：

- 本机 Maven 本地仓库在 `C:\Users\...\.m2`，沙箱不可写；外网直连 Maven Central / npm registry 不通
  （只有 VPN 工具内的代理可用）。新增 Maven 插件无法下载，`mvn test` 只能用已缓存的依赖。
- Node 侧可用，且 `smart-admin-web/node_modules` 里已装好 ESLint/Prettier。

候选方案：

1. 强行引入 Spotless/ArchUnit，等有网时再跑 → 门禁长期不可执行，等于没有；
2. 自研零依赖 Node 检查（本方案）→ 立刻可跑，能覆盖真正关心的规则；
3. 只靠 review → 无法约束 AI。

## 决策

**门禁实现为 `tools/checks/*.mjs`：只用 Node 内置模块，零依赖、离线、跨平台。**

覆盖：AGENTS.md 完整性、模块依赖矩阵与跨模块 import、Java 静态禁区与包路径、
ADR/文档链接、OpenAPI 契约、SQL 迁移规范、明文凭据、提交信息。

存量债务用 ratchet（`legacy-java.json`）：新文件零违规，老文件不得新增。

## 后果

**好处**

- 任何环境（本机、CI、离线）一条 `node tools/checks/all.mjs` 2 秒内给出结论。
- 规则可读、可改、失败信息可定制，AI 能据此自查闭环。
- 不引入新的供应链风险与版本升级负担。

**代价**

- 检查能力弱于成熟工具：没有完整 AST、没有字节码级架构分析、没有自动修复。
  例如无法检测「service 调用了本模块 dao 之外的 mapper」这类语义问题。
- 维护成本落在项目自己身上；规则错了会误伤。
- 不是业界标准，新人需要读 `docs/quality-gates.md`。

**退出条件**

当 CI 能稳定访问 Maven Central/npm 时，按顺序迁移：
Spotless（格式，可 ratchet）→ Checkstyle（规则集只用我们已实现的部分）→ ArchUnit（模块边界），
自研脚本保留 AGENTS.md/文档/契约/SQL 这些“项目特有”的检查。
