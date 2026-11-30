# AGENTS.md · fun-campus-core

## 职责

与业务无关的地基：统一响应体 `ResponseDTO`、`PageResult`、错误码（`common/code`）、
`BusinessException`、全局异常处理 `GlobalExceptionHandler`、通用工具与配置、Swagger 配置。

## 边界

- 允许依赖：**无**（矩阵中 core 的依赖列表为空）。需要第三方库时先在根 `pom.xml` 的 `dependencyManagement` 登记。
- 禁止：任何 `com.akkkka.admin.*`（业务/后台）、任何 `com.akkkka.module.support.*` 实现类、任何数据库表。
- 新增错误码：写进 `common/code` 的分段枚举，不要在业务代码里写魔法数字。
- 改 `ResponseDTO` / `GlobalExceptionHandler` 属于**全站契约变更**：先写 ADR，再改前端与契约快照。

## 验证命令

```powershell
scripts\fc.ps1 check
$env:JAVA_HOME = 'F:\java21'
$mvn = 'F:\apache-maven-3.9.16\bin\mvn.cmd'
& $mvn -B -pl fun-campus-core -am test
```
