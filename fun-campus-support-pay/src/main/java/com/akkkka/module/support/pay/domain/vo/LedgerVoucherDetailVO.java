package com.akkkka.module.support.pay.domain.vo;

import java.util.List;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

/**
 * 记账凭证详情 VO（凭证头 + 借贷分录）
 *
 * @Author akkkka114514
 * @Date 2026-10-16
 * @Copyright akkkka114514
 */
@Data
public class LedgerVoucherDetailVO {

    @Schema(description = "凭证头")
    private LedgerVoucherVO voucher;

    @Schema(description = "分录列表（先借后贷）")
    private List<LedgerEntryVO> entries;
}
