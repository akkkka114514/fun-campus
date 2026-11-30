# ADR-0003：支付渠道 SPI + 独立 Mock 模块

## 状态

已接受（2026-11-30）

## 背景

付费活动需要对接第三方支付：下单、异步回调、退款、打款、对账。
真实渠道（微信/支付宝/校园统一支付）接入周期长、需要资质与回调公网地址；
开发与测试不能依赖真实资金链路，但又要验证签名、幂等、超时、回调乱序等边界。

候选方案：

1. 直接在业务 service 里 if/else 调用具体渠道 SDK；
2. 抽象 `PaymentChannel` 接口，渠道实现独立模块，`pay.channel` 选择；
3. 引入外部支付网关/中间件。

## 决策

采用 **端口-适配器（SPI）**：

- `fun-campus-support-pay` 定义 `PaymentChannel`、`PaymentOrderPort`、`PaymentRefundPort`、
  `PaymentBusinessPort`，负责编排、验签、幂等、账本、对账、熔断，**不认识任何具体渠道**。
- `fun-campus-support-pay-mock` 实现 mock 渠道与收银台，提供 HMAC-SHA256 签名、时间戳防重放、
  异步回调投递与失败重投，仅 `pay.channel=mock` 时装配。
- 业务侧（`funcampus`）实现 `PaymentBusinessPortImpl`，支付成功/退款后反向回调订单与报名状态。
- 回调幂等：`(channel, out_trade_no)` 唯一键 + 状态条件更新；出站调用由
  `ChannelCallGuard` + `ChannelCircuitBreaker` 保护。

## 后果

**好处**

- 生产接入真实渠道只需新增一个模块实现 SPI，核心支付模块零改动。
- 本地/CI 可完整跑付费报名、退款、对账链路，不需要外网与资质。
- 资金链路可被单测覆盖（Pay/Payout/Recon/Ledger 均有测试）。

**代价**

- 抽象层增加代码量；渠道特有字段需要通过扩展字段/JSON 透传，不能污染端口签名。
- mock 行为与真实渠道存在差异（签名算法、回调时序），联调阶段仍需真实渠道沙箱验证。
- `support-pay-mock` 依赖 `support-pay`，方向单向，禁止核心反向依赖 mock（矩阵已强制）。
