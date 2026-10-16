package com.akkkka.module.support.pay.domain.vo;

import java.time.LocalDate;
import java.time.LocalDateTime;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

/**
 * 对账差异 VO（管理端差异明细）
 *
 * @Author akkkka114514
 * @Date 2026-10-16
 * @Copyright akkkka114514
 */
@Data
public class ReconDiffVO {

    @Schema(description = "差异id")
    private Long id;

    @Schema(description = "批次id")
    private Long batchId;

    @Schema(description = "批次号")
    private String batchNo;

    @Schema(description = "对账日期")
    private LocalDate billDate;

    @Schema(description = "差异类型：1-渠道有平台无 2-平台有渠道无 3-金额不一致 4-收款商户号不一致")
    private Integer diffType;

    @Schema(description = "差异类型名称")
    private String diffTypeName;

    @Schema(description = "业务类型：1-支付 2-退款")
    private Integer bizType;

    @Schema(description = "业务类型名称")
    private String bizTypeName;

    @Schema(description = "业务单号")
    private String bizNo;

    @Schema(description = "平台金额（分）")
    private Integer platformAmountFen;

    @Schema(description = "渠道金额（分）")
    private Integer channelAmountFen;

    @Schema(description = "平台收款商户号")
    private String platformPayeeNo;

    @Schema(description = "渠道收款商户号")
    private String channelPayeeNo;

    @Schema(description = "渠道流水号")
    private String channelBillNo;

    @Schema(description = "处理状态：0-待处理 1-已处理 2-已忽略")
    private Integer handleStatus;

    @Schema(description = "处理状态名称")
    private String handleStatusName;

    @Schema(description = "处理备注")
    private String handleRemark;

    @Schema(description = "处理时间")
    private LocalDateTime handleTime;

    @Schema(description = "处理人（管理端用户id）")
    private Long handleBy;

    @Schema(description = "创建时间")
    private LocalDateTime createTime;
}
