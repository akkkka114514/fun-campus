# AGENTS.md · fun-campus-admin

## 职责

唯一启动模块：`AdminApplication`、MVC/拦截器配置（`config/`、`interceptor/`）、
各环境 `application.yaml`、操作日志切面装配、集成测试（`src/test/java/.../integration`）。

## 边界

- 允许依赖：矩阵中全部模块（`system`、`funcampus`、`core`、`base`、`log`、`feature`、`ai`、`pay`、`pay-mock`）。
- 禁止：在这里写业务规则；业务能力必须由对应模块提供。controller 也不要放这里。
- `application.yaml` 只放应用装配级配置；通用配置在 `fun-campus-core` 的 `sa-base.yaml`。
- `pre` / `prod` 配置禁止明文凭据（`secrets` 门禁强制）。
- `BaseIntegrationTest` 是集成测试基线：依赖真实 MySQL/Redis、方法级事务回滚，禁止改成会污染开发库的行为。

## 验证命令

```powershell
scripts\fc.ps1 check
$env:JAVA_HOME = 'F:\java21'
$mvn = 'F:\apache-maven-3.9.16\bin\mvn.cmd'
& $mvn -B -pl fun-campus-admin -am test
scripts\fc.ps1 api:check
```

## 局部禁忌

- 不要改端口约定：`dev`=1024，`test`=11024。
- 不要移除 `--localPath` 的启动参数处理（日志目录依赖它）。
- 新增拦截器必须评估白名单（swagger、actuator、支付回调）。
