# AGENTS.md · fun-campus-support-feature

## 职责

通用功能能力：文件存储（本地 / S3 兼容）、站内信、帮助文档、意见反馈、代码生成器、表配置。

## 边界

- 允许依赖：`fun-campus-support-base`。
- 禁止：`com.akkkka.admin.*`；文件服务不得感知业务实体（只存 key/URL）。
- 文件路径与 URL 必须经过 `FileService`，禁止业务模块自行拼 `upload-path`。
- 站内信模板改动会影响系统与支付回调的通知，改前 grep 调用方。

## 验证命令

```powershell
scripts\fc.ps1 check
$env:JAVA_HOME = 'F:\java21'
$mvn = 'F:\apache-maven-3.9.16\bin\mvn.cmd'
& $mvn -B -pl fun-campus-support-feature -am test
```
