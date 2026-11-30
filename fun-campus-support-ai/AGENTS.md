# AGENTS.md · fun-campus-support-ai

## 职责

AI 校园助手：Spring AI 双模型（DeepSeek 对话 + 百炼向量）、手写 RAG 检索、工具调用、SSE 流式输出。

## 边界

- 允许依赖：`fun-campus-support-base`。
- 禁止：直接访问业务库/业务 `dao`；业务数据只能通过调用方实现的 `ActivityQueryPort` 获取。
- 未配置 `FUN_CAMPUS_AI_CHAT_API_KEY` / `FUN_CAMPUS_AI_EMBEDDING_API_KEY` 时必须正常降级，**不得**让应用启动失败。
- 工具调用的参数与返回都要有 schema 说明，新增工具需同步 `schemas/openapi.json`（若暴露 HTTP）。

## 验证命令

```powershell
scripts\fc.ps1 check
$env:JAVA_HOME = 'F:\java21'
$mvn = 'F:\apache-maven-3.9.16\bin\mvn.cmd'
& $mvn -B -pl fun-campus-support-ai -am test
```
