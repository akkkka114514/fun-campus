# AGENTS.md · fun-campus-system

## 职责

后台侧：后台用户、角色、菜单、权限、数据范围、后台登录、通知公告、站内消息。

## 边界

- 允许依赖：`fun-campus-core`、`fun-campus-support-base`、`fun-campus-support-log`、`fun-campus-support-feature`。
- 禁止：依赖 `fun-campus-funcampus`（业务反向依赖后台），也不允许引用 `com.akkkka.admin.module.business.*`。
- 权限相关改动必须同时检查：菜单/角色授权 SQL、`AdminInterceptor`、前端路由，三者任一漏改都会造成越权或白屏。
- 学生端（门户）用户属于 `funcampus`，不要在本模块里实现门户登录。

## 验证命令

```powershell
scripts\fc.ps1 check
$env:JAVA_HOME = 'F:\java21'
$mvn = 'F:\apache-maven-3.9.16\bin\mvn.cmd'
& $mvn -B -pl fun-campus-system -am test
```
