# 质量门禁清单

一条命令跑全部：`scripts/fc.ps1 check`（等价于 `node tools/checks/all.mjs`）。
所有门禁都是**离线、零依赖、跨平台**的，CI 与本地跑的是同一套代码。

## 1. 门禁总表

| id | 拦住什么 | 实现 | 失败时怎么办 |
|----|----------|------|--------------|
| `agents` | AGENTS.md 缺章节、引用不存在的路径、模块缺局部约定 | `tools/checks/agents.mjs` | 按提示补章节/改路径；模块目录新增时补 `AGENTS.md` |
| `boundaries` | 新增未登记的模块依赖、`support-*` 引用业务包、前端页面直连 axios | `tools/checks/boundaries.mjs` | 先写 ADR → 改 `MATRIX` → 改 pom；或改回依赖 |
| `java` | 通配符 import、`System.out`、`printStackTrace`、空 catch、`@Autowired`、包路径不符、controller 命名 | `tools/checks/java.mjs` + `legacy-java.json` | 新文件直接改；老文件不得新增违规 |
| `docs` | 缺必备文档、ADR 命名（`YYYYMMDD-NNNN-slug.md`）/编号连续性/章节/状态不合规、索引漏项、相对链接失效 | `tools/checks/docs.mjs` | 补文件/补链接/改编号（编号不可复用）；新建用 `npm run adr:new` |
| `contract` | OpenAPI 快照缺失或结构异常；`--live` 时与服务端漂移 | `tools/checks/contract.mjs` | 启动后端后 `fc api:update`，随代码一起提交快照 |
| `sql` | 合并脚本被破坏、迁移文件命名/头部缺失、未标注的破坏性语句 | `tools/checks/sql.mjs` | 按 `sql_script/mysql/migrations/README.md` 修正 |
| `secrets` | `pre/prod` 配置出现明文口令、仓库出现私钥 | `tools/checks/secrets.mjs` | 改成 `${ENV_VAR}`；本地默认值只允许在 dev/test |
| `commits` | 提交信息不符合 Conventional Commits | `tools/checks/commits.mjs` | 改写提交信息（本地用 `git commit --amend`，PR 用 squash） |

## 2. 本地命令

```powershell
scripts\fc.ps1 check              # 全部门禁（离线，~2s）
scripts\fc.ps1 check -Live        # 额外比对运行中的接口文档
scripts\fc.ps1 verify             # check + 编译 + 单测
scripts\fc.ps1 test               # 后端全量测试（需 MySQL/Redis）
scripts\fc.ps1 api:update         # 重新导出 schemas/openapi.json
scripts\fc.ps1 static             # 静态分析：SpotBugs+find-sec-bugs / PMD+p3c（opt-in，慢，需联网首次下载插件）
scripts\fc.ps1 static -UpdateBaseline   # 冻结/收缩存量基线（改完必须提交 config/static-analysis-baseline.json）
```

> 静态分析**不属于** `fc check`：它要跑完整编译、首次还要联网拉插件，慢且依赖网络。
> 门禁表里没有它，`check` 也不会调用它。它由 `fc static` 手动触发、由 CI 的 `static-analysis` job 跑。

## 3. CI 对应关系

| CI job | 跑的步骤 | 说明 |
|--------|----------|------|
| `governance` | `git log base..head → tmp/commit-messages.txt` + `node tools/checks/all.mjs` + SQL 冻结检查 | 门禁 + 契约快照存在性 + 提交信息（PR 范围）+ 合并脚本被改却无迁移文件 |
| `backend` | 初始化空库后 `mvn -B test`（MySQL/Redis service 容器） | 单测 + 集成测试 + `ApiContractSnapshotTest` 契约一致性 |
| `frontend` | `npm ci && npm run lint && npm run build:prod` | 管理端质量门禁 |
| `student-app` | `npm ci && npm run build:h5` | 学生端至少保证可构建 |
| `static-analysis` | `mvn -Pstatic-analysis process-classes` + `report.mjs` + `static-analysis.mjs` | **阻塞新增**：SpotBugs+find-sec-bugs / PMD+p3c；存量进基线，ratchet 只拦增量；产物归档 |

CI 必须 **阻塞合并**，且全流程目标 < 5 分钟；慢下来的门禁会被绕过，等于没有。

## 4. 存量债务策略（ratchet）

历史代码里已经存在的违规不会让门禁变红，但会被记录：

- `tools/checks/legacy-java.json`：存量文件及其违规规则 id。2026-11-30 存量改造后已清零（`{}`）：109 个历史文件全部改完，之后任何新文件都必须零违规。
- `tools/checks/legacy-commits.json`：门禁引入前的历史提交标题（当前 1 条），只减不增。
- 规则：**新文件零违规；老文件不能新增违规**。清理完一个文件后执行
  `node tools/checks/all.mjs --only=java --update-legacy` 收缩清单，清单只会越来越小。
- 管理端 Prettier 同理：全量格式检查目前不阻塞，只检查改动文件（`npm run format:check`）。
- `config/static-analysis-baseline.json`：静态分析存量基线（按 `文件|规则` / `类|类型` 计数）。新问题会让 `fc static` 与 CI 的 `static-analysis` job **失败并阻塞合并**，澄清后执行 `fc static -UpdateBaseline` 收缩并提交。
  纯风格规则已从 `tools/static-analysis/pmd-ruleset.xml` 剔除（javadoc 强制、全小写包名、@author、枚举注释、集合初始容量）；`EI_EXPOSE_REP*` 在 `spotbugs-exclude.xml` 中豁免（POJO 暴露可变集合属既有设计）。误报请走这两处的显式豁免，不要关掉 job。
  **基线必须在 LF 行尾环境生成**（PMD 的 `RemoveCommentedCodeRule` 对 CRLF 敏感，Windows 本地会比 CI 少报，基线偏低会让 CI 的 ratchet 失败）；
  推荐在干净克隆里生成，注意 `maven-pmd-plugin` 的 `analysisCache` 已关闭以保证可复现。

## 5. 门禁的元规则

1. 新增一条规范前先问：能不能写成上面这种检查？能就写检查，不写只有文字的规定。
2. 检查必须先对当前代码库跑绿（必要时用 ratchet），否则第一个 PR 就会绕过它。
3. 门禁失败信息必须包含**文件、规则、修复动作**三要素，让 AI 能自己闭环。
4. 改门禁本身要写 ADR 或至少在 PR 描述里说明；禁止为了让 PR 变绿而清空 `legacy-java.json`。
