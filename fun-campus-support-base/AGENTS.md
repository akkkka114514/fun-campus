# AGENTS.md · fun-campus-support-base

## 职责

技术支撑能力：Redis/Cache、验证码、防重复提交、接口加解密、数据脱敏、字典、
邮件、SmartJob 定时任务框架、配置热加载、心跳、安全防护。

## 边界

- 允许依赖：`fun-campus-core`。
- 禁止：任何 `com.akkkka.admin.*` 业务/后台代码；禁止在这里写校园业务规则（活动/报名/支付语义）。
- 对外只暴露 `service` 与 `*Manager`；业务模块不要直接操作 `RedisTemplate`，走 `RedisService`。
- 定时任务框架改动影响全局：`smart.job.enabled` 必须保持可在测试中关闭。

## 验证命令

```powershell
scripts\fc.ps1 check
$env:JAVA_HOME = 'F:\java21'
$mvn = 'F:\apache-maven-3.9.16\bin\mvn.cmd'
& $mvn -B -pl fun-campus-support-base -am test
```
