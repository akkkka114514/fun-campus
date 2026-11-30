# ADR-0005：数据库变更——合并脚本作为基线，新增迁移文件

## 状态

已接受（2026-11-30）

## 背景

此前唯一的建库入口是 `sql_script/mysql/fun-campus-merged.sql`（约 700 KB，全量 DDL + 初始数据）。
修改表结构只能直接改这个文件，导致：

- 无法知道「线上库现在是什么结构」；
- 已部署环境升级没有可执行脚本，只能手工比对；
- AI 代理改表时容易顺手重写整份 DDL，diff 不可读、不可回滚。

候选方案：

1. 引入 Flyway/Liquibase —— 标准做法，但需要新 Maven 依赖（当前环境不可下载，见 ADR-0004）；
2. 保留合并脚本为基线，新增 `migrations/NNNN-*.sql` 顺序文件（本方案）；
3. 继续直接改合并脚本，靠 review —— 已知不可行。

## 决策

- `fun-campus-merged.sql` 冻结为**新环境初始化基线**，此后禁止直接修改（`sql` 门禁校验其完整性）。
- 所有增量变更进入 `sql_script/mysql/migrations/`，命名 `NNNN-kebab-case.sql`，编号连续。
- 每个文件必须有头注释：`-- migration:` / `-- author:` / `-- date:` / `-- rollback:`。
- 破坏性语句（DROP TABLE / DROP COLUMN / TRUNCATE）默认禁止；确需执行时同行标注
  `-- destructive-approved`，并在 PR 中由 CODEOWNERS 人工复核。
- 流程遵循 expand/contract：加新列并双写 → 切读 → 停止写旧列 → 删除旧列（删除单独立迁移）。

## 后果

**好处**

- 每次结构变更都有独立、可 review、可回滚的文件；AI 生成的 SQL 有固定形状。
- 新环境初始化仍然一条命令；老环境按编号补齐。
- 未来迁移到 Flyway 时，这些文件就是现成的版本脚本。

**代价**

- 需要人工维护「已应用到哪个环境」的记录（Flyway 的 schema history 暂由部署流程手工记录）。
- 开发库若直接改表，代码里缺少对应迁移会导致他人环境起不来；约定：先写迁移再改库。
- 合并脚本会逐渐落后于最新结构，新环境初始化后仍需跑完 migrations（README 已注明）。

**待办**

- 引入 Flyway（依赖可用时）并把这些文件标记为 `V1__` 系列；
- 在 CI 中增加「合并脚本 + migrations 全量执行到空库」的集成校验。
