package com.akkkka.module.support.pay.domain.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

/**
 * 主体可结算余额 VO（管理端发起打款：选主体 + 展示可打款上限）
 * <p>
 * 可结算余额 = 「主体待结算」账户余额（已支付 - 已退款 - 已打款），
 * 即该主体当前可打款的最大金额
 *
 * @Author akkkka114514
 * @Date 2026-10-16
 * @Copyright akkkka114514
 */
@Data
public class PayoutBalanceVO {

    @Schema(description = "收款商户号")
    private String payeeAccountNo;

    @Schema(description = "收款主体名称")
    private String payeeName;

    @Schema(description = "可结算余额（分，主体待结算余额）")
    private Long balanceFen;

    @Schema(description = "是否有打款中单据（true 时暂不可发起）")
    private Boolean processingFlag;
}
