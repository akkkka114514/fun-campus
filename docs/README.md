# 文档索引

| 文档 | 回答什么问题 | 什么时候读 |
|------|--------------|------------|
| [AGENTS.md](../AGENTS.md) | 怎么开工、命令是什么、什么不能动 | 每次接手任务先读 |
| [architecture.md](./architecture.md) | 模块怎么分、请求怎么走、钱怎么流转 | 改结构/加模块/排查链路 |
| [conventions.md](./conventions.md) | 代码怎么写、异常/事务/契约怎么处理 | 写代码前 |
| [contracts.md](./contracts.md) | 接口契约怎么改、什么算破坏性变更 | 改接口前后 |
| [quality-gates.md](./quality-gates.md) | 有哪些门禁、失败怎么修 | 提交前 / CI 红灯 |
| [adr/README.md](./adr/README.md) | 为什么是现在这个方案 | 想推翻某个设计之前 |
| [DSH开发环境工具链.md](./DSH开发环境工具链.md) | 本机工具链与 DSH 沙箱约束 | 环境跑不起来时 |

## 写文档的规则

1. 事实型文档（架构、契约、门禁）必须与代码同步改；不同步会被 `docs` 门禁或 review 拦住。
2. 决策型文档（ADR）只追加、不改历史；被推翻就新写一条并标注「已取代」。
3. 面向 AI 的文档（AGENTS.md）只写「能执行的东西」：路径、命令、边界、DoD。
