# 数据库迁移目录

`fun-campus-merged.sql` 是**初始化基线**；此后任何表结构 / 索引 / 数据订正都必须在
本目录新增一个迁移文件，按顺序执行，不允许再直接改合并脚本（见 [ADR-0005](../docs/adr/20261130-0005-db-migration.md)）。

命名：`NNNN-kebab-case.sql`，四位编号连续。

每个文件必须带头部注释：

```sql
-- migration: 给活动表增加报名截止提醒字段
-- author: <你的名字或 AI 代理>
-- date: 2026-11-30
-- rollback: ALTER TABLE activity DROP COLUMN remind_before_minutes;
```

破坏性语句（`DROP TABLE` / `DROP COLUMN` / `TRUNCATE`）必须使用 expand/contract：
先加新列并双写，切读之后再删旧列；确需直接删除时，在同一行标注
`-- destructive-approved` 并在文件头写清备份与回滚步骤，由 CODEOWNERS 人工复核。
