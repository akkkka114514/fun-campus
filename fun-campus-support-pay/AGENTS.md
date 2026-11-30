# AGENTS.md · fun-campus-support-pay

## 职责

资金链路编排：预支付、回调受理与验签、退款、打款、账本、对账、渠道熔断。
对业务只暴露 `PaymentChannel`（渠道 SPI）与 `PaymentBusinessPort` / `PaymentOrderPort` / `PaymentRefundPort`（业务回调端口）。

## 边界

- 允许依赖：`fun-campus-core`、`fun-campus-support-feature`。
- 禁止：`com.akkkka.admin.*`；**不得直接修改订单/报名状态**（通过 `PaymentBusinessPort` 回调业务实现）。
- 禁止新增对 `fun-campus-support-pay-mock` 的依赖（渠道实现只能单向依赖核心，矩阵已强制）。
- 金额只用「分」的整数；回调幂等依赖唯一键 + 条件更新，不要引入分布式锁。
- 改动本模块视为高风险：必须补单测/集成测试，并在 PR 描述里写清资金影响与回滚方式。

## 验证命令

```powershell
scripts\fc.ps1 check
$env:JAVA_HOME = 'F:\java21'
$mvn = 'F:\apache-maven-3.9.16\bin\mvn.cmd'
& $mvn -B -pl fun-campus-support-pay -am test
```
