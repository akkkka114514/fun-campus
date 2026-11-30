# AGENTS.md · fun-campus-support-pay-mock

## 职责

Mock 第三方支付渠道：HMAC-SHA256 签名、时间戳防重放、异步回调投递与失败重投、收银台页面。
仅在 `pay.channel=mock` 时装配，供本地与集成测试跑通付费链路。

## 边界

- 允许依赖：`fun-campus-support-pay`（单向）。
- 禁止：被 `fun-campus-support-pay` 反向依赖；承载真实业务规则；在生产 profile 默认启用。
- 回调地址、商户号、密钥全部来自 `pay.mock.*` 配置，禁止硬编码。

## 验证命令

```powershell
scripts\fc.ps1 check
$env:JAVA_HOME = 'F:\java21'
$mvn = 'F:\apache-maven-3.9.16\bin\mvn.cmd'
& $mvn -B -pl fun-campus-support-pay-mock -am test
```
