# ADR-0007：生产配置凭据环境变量化

## 状态

已接受（2026-11-30）

## 背景

`pre` / `prod` 的 `sa-base.yaml` 里存在明文口令：数据库 root 密码、Druid 监控账号、
SMTP 邮箱授权码、Knife4j Basic 密码，且与 dev 共用同一套值。仓库是公开的 GitHub 仓库
（`akkkka114514/fun-campus`），这等于把生产口令提交进了历史。

候选方案：

1. 只删掉 prod 文件里的口令，部署时手改 —— 不可审计，容易被改回去；
2. 全部改 `${ENV_VAR}`，无默认值 —— 未配置时启动失败（fail fast）；
3. 引入配置中心 / Vault —— 当前规模过重。

## 决策

采用方案 2，并用 `secrets` 门禁强制：

- `spring.datasource.password: ${DB_PASSWORD}`（**无默认值**，未设置直接启动失败）；
- `username: ${DB_USERNAME:root}`、Druid `${DRUID_USERNAME:druid}` / `${DRUID_PASSWORD:}`；
- 邮件 `${MAIL_USERNAME:lab1024@163.com}` / `${MAIL_PASSWORD:}`；
- Knife4j `${KNIFE4J_BASIC_USERNAME:api}` / `${KNIFE4J_BASIC_PASSWORD:}`；
- `dev` / `test` 保留本地默认值（不离开开发机），门禁只检查 `pre` / `prod`；
- 门禁同时扫描仓库中的私钥文件，禁止提交。

## 后果

**好处**

- 生产部署需要显式注入的环境变量清单，口令不再进仓库；轮换口令不需要改代码。
- 缺配置时启动即失败，而不是静默用默认口令连上生产库。

**代价**

- **部署流程必须补环境变量**，否则 `prod` 启动失败（这是有意的破坏性变更，已在本 ADR 记录）。
- 已泄露的口令仍在 git 历史中：需要在实际部署环境**轮换密码**，历史清理（filter-repo）单独立项。
- `dev` 里仍有本地口令，属于“开发机便利”与“仓库干净”的折中；后续可统一为 `.env` + 本地覆盖。
