# 改动说明（PR 四问，必答）

## 1. 改了什么

<!-- 文件/模块/接口，一段话 -->

## 2. 为什么

<!-- 关联 issue 或 ADR；如果是修复，写清根因 -->

## 3. 怎么验证

- [ ] `scripts\fc.ps1 check` 通过
- [ ] 相关测试通过（命令：）
- [ ] 改接口 → `schemas/openapi.json` 已更新
- [ ] 改表 → `sql_script/mysql/migrations/` 有迁移文件
- [ ] 前端改动 → `npm run lint` + `npm run build:prod`
- [ ] 手动验证（截图/日志/curl）：

## 4. 风险与回滚

<!-- 影响面、灰度/开关、回滚步骤；涉及支付/数据/权限必须写 -->

## 检查项

- [ ] 一个 PR 只做一件事（AI 生成的分支 ≤ 400 行 diff）
- [ ] 没有直接修改 `fun-campus-merged.sql`、`schemas/openapi.json`（手改）、`legacy-java.json`（扩清单）
- [ ] 没有把明文凭据写回配置
- [ ] 架构/依赖/门禁变更已附 ADR
