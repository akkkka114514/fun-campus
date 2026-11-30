# AGENTS.md · fun-campus-support-log

## 职责

审计能力：操作日志（`operatelog`）、登录日志（`loginlog`）、变更日志（`changelog`）、
数据追踪（`datatracer`）。以切面 + 查询接口为主。

## 边界

- 允许依赖：`fun-campus-core`、`fun-campus-support-base`。
- 禁止：引用 `com.akkkka.admin.*`；在切面里修改业务状态（只观察，不干预）。
- 新增日志类型必须同时定义表字段变更（走 `sql_script/mysql/migrations/`）与查询接口。
- 切面异常不得影响主流程：日志失败只能 `log.warn`。

## 验证命令

```powershell
scripts\fc.ps1 check
$env:JAVA_HOME = 'F:\java21'
$mvn = 'F:\apache-maven-3.9.16\bin\mvn.cmd'
& $mvn -B -pl fun-campus-support-log -am test
```
