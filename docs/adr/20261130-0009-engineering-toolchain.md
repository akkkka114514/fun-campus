# ADR-0009：工程工具链 —— AI 上下文打包 / 图示 / 架构模型 / ADR 工具 / 规格驱动

## 状态

已接受（2026-11-30）。

> **决策变更**：本 ADR 的早先版本曾判定「拒绝 adr-tools 与 log4brains」「暂缓 Spec Kit」。
> 2026-11-30 经确认改为全部采用，并同步修改 `docs` 门禁以兼容新命名。
> 早先的拒绝理由（格式冲突、治理重叠）并未失效——它们被转化为本文「后果」里的风险项，
> 由门禁改造与补丁来消化，而不是靠忽略问题。

## 背景

需求：在本仓库引入 Repomix、adr-tools、log4brains、GitHub Spec Kit、Structurizr、Mermaid。

六者能力边界完全不同：AI 上下文打包、ADR 脚手架、ADR 站点、规格驱动流程、C4 架构模型、图示渲染，
不能当成「装六个包」。落地前实测到的环境事实：

- npm 与 `node fetch`、Python `urllib` 可用；PowerShell 的 .NET 栈与 git 的 schannel 直连失败
  （git 需 `-c http.sslBackend=openssl`）。
- npm 默认缓存在 `%LOCALAPPDATA%`，沙箱不可写 → 必须 `npm_config_cache=<workspace>/tmp/npm-cache`。
- `puppeteer` postinstall、Git Bash、Next.js 构建都会 `spawn EPERM`（受限沙箱）→ 需 `danger-full-access`。
- `docs` 门禁原先强制 `NNNN-kebab-case.md` 与中文四章节，和 adr-tools/log4brains 的原生约定冲突。

## 决策

### 1. ADR 命名改为 `YYYYMMDD-NNNN-kebab-case.md`

双前缀各有分工：`YYYYMMDD` 供 log4brains 排序与建站，`NNNN` 保留决策序列与连续性校验。
不能只用 `YYYYMMDD`：9 条 ADR 同一天创建，排序会退化为字母序，丢掉 0001→0009 的脉络。

### 2. `docs` 门禁改造（`tools/checks/docs.mjs`）

- 文件名接受 `YYYYMMDD-NNNN-slug.md`，并校验日期段是合法日期；
- 编号连续性按 `NNNN` 排序判断，而不是按文件名排序；
- 章节接受中文（状态/背景/决策/后果）或英文（Status/Context/Decision/Consequences）；
- 状态行接受中英文加粗/裸写；索引收录要求保留。

### 3. 采用的工具与位置

| 工具 | 版本 | 位置 / 产物 | 备注 |
|------|------|-------------|------|
| Repomix | 1.14.0 | 根 devDependency，输出 `tmp/` | 1.15+ 要求 Node 22，本机 Node 20 故被钉住 |
| Mermaid | 11.17.2 + CLI 11.17.1 | 根 devDependency | `--ignore-scripts` 不下载 Chromium，用 `PUPPETEER_EXECUTABLE_PATH` 指向本机 Edge |
| Structurizr CLI | v2025.11.09 | `tools/structurizr/`（104 MB，gitignored） | `export -format mermaid` 与 Mermaid 链路闭环 |
| adr-tools | master zipball | `tools/adr-tools/`（82 KB，随仓库分发） | GPL-3.0；**6 处本地补丁**见 `tools/adr-tools/LOCAL-PATCHES.md` |
| log4brains | 1.1.0 | 根 devDependency，产物 `.log4brains/out`（gitignored） | 需把 React 钉到 17，见风险 R1 |
| Spec Kit | specify 1.4.6.dev0 | `.specify/` + `.dsh/skills/`（随仓库分发）；CLI 装到 `tools/spec-kit/`（gitignored） | `--integration dsh`：产出 DSH 原生技能，且**不碰 AGENTS.md** |

### 4. 关键实现细节

- **adr-tools 补丁**：编号剥离日期、文件名加日期前缀、`ADR_SLUG` 支持中文标题、`NUMBER` 零填充、
  自动更新索引、`## 状态` 下可插入 supersede 链接。中文标题无法由 `tr` 推导 ASCII slug
  （C/C.utf8 的 `[:alnum:]` 只认 ASCII），故要求显式 `ADR_SLUG`，缺失时兜底 `adr-<编号>`。
- **不执行 `log4brains init`**：它会把 `template.md`/`index.md` 写进 `docs/adr/`，与门禁命名冲突；
  改为手写 `.log4brains.yml`，模板放 `docs/adr/templates/`（子目录不被门禁扫描）。
- **Spec Kit 选择 `dsh` 集成**：写到 `.dsh/skills/<name>/SKILL.md`，随仓库分发给团队与 AI；
  它明确不接管 `AGENTS.md`，因此与 ADR-0006 的治理模型可以共存。

## 后果

**好处**

- AI 上下文可一键打包（Repomix），图示与架构模型有可复现链路（Structurizr → Mermaid → SVG）。
- ADR 有脚手架（`adr new`）与站点（log4brains），新建 ADR 不再靠复制粘贴，索引不会漏。
- Spec Kit 的 `/speckit-*` 技能随仓库分发，任何人在 DSH 里直接可用，无需各自安装。
- 以上全部**不进入** `fc check`：本地门禁仍是零依赖、离线、2 秒。

**代价**

- 根 `package.json` 承载约 420 个开发依赖；`tools/structurizr/` 本地占 104 MB、`tools/spec-kit/` 约 200 MB（均不入库）。
- 仓库引入 GPL-3.0 的第三方脚本（adr-tools）。它是独立可执行工具、不参与构建或链接，
  许可证文件随源码保留；但团队需知悉其许可属性。
- 渲染 / 建站 / Git Bash 类命令在 DSH 沙箱内需要提权，属已知操作成本。
- ADR 编号规则变复杂（双前缀），新人需读一次本 ADR。

**风险**

| 编号 | 风险 | 应对 |
|------|------|------|
| R1 | **React 主版本冲突**：`@mermaid-js/mermaid-cli` 经 `@zenuml/core` 引入 React 19，log4brains 预构建产物基于 React 17，冲突导致 Next.js 预渲染报 `Minified React error #258` | 已在 `package.json` 用 `overrides` 把 `react`/`react-dom` 钉到 17.0.2；副作用是 ZenUML 图可能不可用（本仓库不使用） |
| R2 | 升级 Node 后 Repomix/adr-tools 行为漂移 | 版本原因已记录；升级 Node 需重跑 `pack:ai`、`adr new`、`adr:site` 三项验证 |
| R3 | adr-tools 补丁在上游升级时丢失 | 补丁清单在 `LOCAL-PATCHES.md`，升级需重打 |
| R4 | Spec Kit 接管 `specs/` 后与 ADR/门禁流程并行 | `specs/` 只作为功能规格，架构决策仍必须走 ADR；两者边界写进团队约定 |
| R5 | 门禁放宽后出现不合规 ADR | 仅放宽命名与语种，编号连续性、章节完整性、索引收录、链接有效性均保留 |

**回滚**

全部为新增文件与开关式配置，回滚 = 删除 `.specify/`、`.dsh/skills/`、`.log4brains.yml`、`.log4brains/`、
`tools/adr-tools/`、`tools/structurizr/`、根 `package.json` 的 devDependencies/scripts/overrides，
并把 `docs/adr/*` 用 `git mv` 还原为 `NNNN-*.md`、恢复 `docs/checks/docs.mjs` 的命名规则。
无数据迁移、无契约变更。

**退出条件**

- 若 Spec Kit 的 `specs/` 与 ADR 流程产生实质冲突，另立 ADR 收敛其职责或移除；
- 若 React 17 钉版本阻碍其它前端工具链，改为把 log4brains 隔离到独立 `node_modules`；
- 若 GPL 组件成为合规障碍，改为不 vendoring、由各开发者自行安装上游 adr-tools 并放弃本地补丁。
