package com.akkkka.module.support.pay.domain.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

/**
 * 记账账户 VO（管理端账户列表：科目 × 收款商户号）
 *
 * @Author akkkka114514
 * @Date 2026-10-16
 * @Copyright akkkka114514
 */
@Data
public class LedgerAccountVO {

    @Schema(description = "账户id")
    private Long id;

    @Schema(description = "科目代码")
    private String subjectCode;

    @Schema(description = "科目名称")
    private String subjectName;

    @Schema(description = "余额方向：1-借 2-贷")
    private Integer balanceDirection;

    @Schema(description = "余额方向名称")
    private String balanceDirectionName;

    @Schema(description = "收款商户号")
    private String payeeAccountNo;

    @Schema(description = "借方发生额累计（分）")
    private Long debitTotalFen;

    @Schema(description = "贷方发生额累计（分）")
    private Long creditTotalFen;

    @Schema(description = "余额（分，按科目余额方向为正）")
    private Long balanceFen;
}
