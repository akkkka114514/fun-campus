package com.akkkka.module.support.pay.domain.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import lombok.Data;

/**
 * 打款渠道受理结果
 * <p>
 * accepted=true 仅代表渠道已受理（等待异步打款结果），不代表到账；
 * accepted=false 时调用方将打款单标记失败并释放防重键
 *
 * author:akkkka114514
 * create at 2026-10-16
 */
@Data
public class PayoutChannelResult {

    /** 渠道是否受理 */
    @Schema(description = "渠道是否受理")
    private boolean accepted;

    /** 渠道打款单号（accepted=true 时有值） */
    @Schema(description = "渠道打款单号（accepted=true 时有值）")
    private String channelPayoutNo;

    /** 受理失败原因（accepted=false 时有值） */
    @Schema(description = "受理失败原因（accepted=false 时有值）")
    private String failReason;
}
