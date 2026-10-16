package com.akkkka.module.support.pay.domain.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

/**
 * 记账分录 VO（凭证详情：借/贷两条分录）
 *
 * @Author akkkka114514
 * @Date 2026-10-16
 * @Copyright akkkka114514
 */
@Data
public class LedgerEntryVO {

    @Schema(description = "分录id")
    private Long id;

    @Schema(description = "方向：1-借 2-贷")
    private Integer direction;

    @Schema(description = "方向名称")
    private String directionName;

    @Schema(description = "科目代码")
    private String subjectCode;

    @Schema(description = "科目名称")
    private String subjectName;

    @Schema(description = "收款商户号")
    private String payeeAccountNo;

    @Schema(description = "金额（分）")
    private Integer amountFen;
}
