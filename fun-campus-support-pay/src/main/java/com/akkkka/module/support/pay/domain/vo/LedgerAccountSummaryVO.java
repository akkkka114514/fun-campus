package com.akkkka.module.support.pay.domain.vo;

import java.util.List;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

/**
 * 记账账户汇总 VO（账户列表 + 试算平衡）
 * <p>
 * 试算平衡：每笔凭证借贷相等，因此全部账户「借方余额合计 = 贷方余额合计」，
 * 简化为资产类余额合计 == 负债类余额合计；不相等说明账务被破坏（漏记分录/并发写坏余额）
 *
 * @Author akkkka114514
 * @Date 2026-10-16
 * @Copyright akkkka114514
 */
@Data
public class LedgerAccountSummaryVO {

    @Schema(description = "账户列表（科目 × 收款商户号）")
    private List<LedgerAccountVO> accounts;

    @Schema(description = "资产类余额合计（分，渠道在途资金）")
    private Long assetTotalFen;

    @Schema(description = "负债类余额合计（分，主体待结算）")
    private Long liabilityTotalFen;

    @Schema(description = "试算是否平衡（资产合计 == 负债合计）")
    private Boolean balanced;
}
