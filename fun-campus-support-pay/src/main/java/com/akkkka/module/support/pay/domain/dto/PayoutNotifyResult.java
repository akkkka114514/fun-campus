package com.akkkka.module.support.pay.domain.dto;

import java.time.LocalDateTime;

import com.akkkka.module.support.pay.constant.PayChannelEnum;
import io.swagger.v3.oas.annotations.media.Schema;

import lombok.Data;

/**
 * 打款回调解析结果
 * <p>
 * 由各渠道 PaymentChannel.parsePayoutCallback 验签解析后产出，
 * 统一收敛到 PayoutService.handlePayoutNotify 处理
 *
 * author:akkkka114514
 * create at 2026-10-16
 */
@Data
public class PayoutNotifyResult {

    /** 渠道 */
    @Schema(description = "渠道")
    private PayChannelEnum channel;

    /** 商户打款单号 */
    @Schema(description = "商户打款单号")
    private String payoutNo;

    /** 渠道打款单号 */
    @Schema(description = "渠道打款单号")
    private String channelPayoutNo;

    /** 打款是否成功 */
    @Schema(description = "打款是否成功")
    private boolean success;

    /** 打款完成时间（渠道侧交易时间；success=true 时有值，记账 biz_time 与对账归账口径取它） */
    @Schema(description = "打款完成时间（success=true 时有值）")
    private LocalDateTime payoutTime;

    /** 失败原因（success=false 时有值） */
    @Schema(description = "失败原因（success=false 时有值）")
    private String failReason;

    /** 回调验签是否失败（true 时回调入口直接应答 FAIL 拒绝，不进入业务处理：防伪造/防重放） */
    @Schema(description = "回调验签是否失败（true 时不进入业务处理，回调入口直接拒绝）")
    private boolean verifyFailed;
}
