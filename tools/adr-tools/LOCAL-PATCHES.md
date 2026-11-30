# 本仓库对 adr-tools 的本地补丁

上游：<https://github.com/npryce/adr-tools>（`master` 分支 zipball，2026-11-30 下载）。
许可证：**GPL-3.0-or-later**（见同目录 `LICENSE.txt`）。本仓库未修改该许可，只做下述适配补丁；
`tools/adr-tools/` 作为独立命令行工具随仓库分发，不与 MIT 许可的项目源码链接。

## 为什么需要补丁

本仓库的 ADR 命名是 `YYYYMMDD-NNNN-kebab-case.md`（日期段给 log4brains 排序，NNNN 段保留决策序列），
而 adr-tools 原生假设 `NNNN-slug.md`。不补丁会出现：

- `adr new` 把 `20261130` 当成编号，生成 `20261131-*.md`；
- 生成的 ADR 不在 `docs/adr/README.md` 索引里，`docs` 门禁直接判红；
- 中文标题推导出的 slug 为空（`tr [:alnum:]` 在 C/C.utf8 下只认 ASCII）；
- 标题渲染成 `ADR-10` 而非 `ADR-0010`。

## 补丁清单

| 文件 | 改动 | 目的 |
|------|------|------|
| `src/adr-new` | `maxid` 先 `sed 's/^[0-9]\{8\}-//'` 再取编号 | 日期段不被当成编号 |
| `src/adr-new` | 文件名改为 `$dateprefix-$newid-$slug.md` | 加日期前缀 |
| `src/adr-new` | 支持 `ADR_SLUG` 环境变量；派生为空时兜底 `adr-<编号>` | 中文标题可生成合法 slug |
| `src/adr-new` | `NUMBER` 占位符改用零填充的 `$newid` | 生成 `ADR-0010` 而非 `ADR-10` |
| `src/adr-new` | 写入后按 `<!-- adr-index-end -->` 标记插入索引行 | 索引不缺项 |
| `src/_adr_add_link` | `/^## (Status\|状态)$/` | 中文 `## 状态` 下也能插入 supersede/amend 链接 |

## 升级步骤

重新下载上游后会丢失补丁，需按上表重打，并在 `docs/adr/README.md` 与 ADR-0009 中记录版本变化。

## 已知限制

- 标题里含 `|` 会破坏索引表的 Markdown 表格，含 `/` 会破坏链接；`adr new` 前请避免。
- `adr new` 依赖 Git Bash（Windows）或 bash（Linux）；DSH 受限沙箱下 bash 无法创建 signal pipe，
  需要 `danger-full-access` 才能执行。
