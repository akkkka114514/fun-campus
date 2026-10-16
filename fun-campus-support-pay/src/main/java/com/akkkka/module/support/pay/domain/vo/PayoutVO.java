package com.akkkka.module.support.pay.domain.vo;

import java.time.LocalDateTime;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

/**
 * 打款单 VO（管理端列表）
 *
 * @Author akkkka114514
 * @Date 2026-10-16
 * @Copyright akkkka114514
 */
@Data
public class PayoutVO {

    @Schema(description = "打款单id")
    private Long id;

    @Schema(description = "打款单号")
    private String payoutNo;

    @Schema(description = "收款商户号")
    private String payeeAccountNo;

    @Schema(description = "收款主体名称")
    private String payeeName;

    @Schema(description = "打款金额（分）")
    private Integer amountFen;

    @Schema(description = "状态：1-打款中 2-打款成功 3-打款失败")
    private Integer status;

    @Schema(description = "状态名称")
    private String statusName;

    @Schema(description = "渠道打款单号")
    private String channelPayoutNo;

    @Schema(description = "触发方式：1-定时任务 2-管理端手动")
    private Integer runType;

    @Schema(description = "触发方式名称")
    private String runTypeName;

    @Schema(description = "失败原因")
    private String failReason;

    @Schema(description = "打款完成时间（渠道侧）")
    private LocalDateTime finishTime;

    @Schema(description = "发起时间")
    private LocalDateTime createTime;
}
