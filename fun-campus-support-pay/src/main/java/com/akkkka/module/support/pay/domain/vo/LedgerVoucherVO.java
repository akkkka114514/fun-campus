package com.akkkka.module.support.pay.domain.vo;

import java.time.LocalDateTime;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

/**
 * 记账凭证 VO（管理端凭证列表）
 *
 * @Author akkkka114514
 * @Date 2026-10-16
 * @Copyright akkkka114514
 */
@Data
public class LedgerVoucherVO {

    @Schema(description = "凭证id")
    private Long id;

    @Schema(description = "凭证号")
    private String voucherNo;

    @Schema(description = "业务类型：1-支付入账 2-退款出账")
    private Integer bizType;

    @Schema(description = "业务类型名称")
    private String bizTypeName;

    @Schema(description = "业务单号（支付=订单号；退款=退款单号）")
    private String bizNo;

    @Schema(description = "关联订单号")
    private String orderNo;

    @Schema(description = "收款商户号")
    private String payeeAccountNo;

    @Schema(description = "金额（分）")
    private Integer amountFen;

    @Schema(description = "渠道单号")
    private String channelOrderNo;

    @Schema(description = "业务发生时间（渠道侧交易时间）")
    private LocalDateTime bizTime;

    @Schema(description = "备注")
    private String remark;
}
