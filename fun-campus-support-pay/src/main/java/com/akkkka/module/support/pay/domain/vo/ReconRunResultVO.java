package com.akkkka.module.support.pay.domain.vo;

import java.time.LocalDate;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

/**
 * 对账执行结果 VO（手动对账/Job 执行后反馈）
 *
 * @Author akkkka114514
 * @Date 2026-10-16
 * @Copyright akkkka114514
 */
@Data
public class ReconRunResultVO {

    @Schema(description = "批次id")
    private Long batchId;

    @Schema(description = "批次号")
    private String batchNo;

    @Schema(description = "对账日期")
    private LocalDate billDate;

    @Schema(description = "平台账笔数")
    private Integer platformCount;

    @Schema(description = "平台账金额合计（分）")
    private Long platformAmountFen;

    @Schema(description = "渠道账笔数")
    private Integer channelCount;

    @Schema(description = "渠道账金额合计（分）")
    private Long channelAmountFen;

    @Schema(description = "差异笔数")
    private Integer diffCount;

    @Schema(description = "状态：1-对平 2-有差异 3-差异已处理")
    private Integer status;

    @Schema(description = "状态名称")
    private String statusName;
}
