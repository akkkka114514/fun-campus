package com.akkkka.module.support.pay.domain.vo;

import java.time.LocalDate;
import java.time.LocalDateTime;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

/**
 * 对账批次 VO（管理端批次列表）
 *
 * @Author akkkka114514
 * @Date 2026-10-16
 * @Copyright akkkka114514
 */
@Data
public class ReconBatchVO {

    @Schema(description = "批次id")
    private Long id;

    @Schema(description = "批次号")
    private String batchNo;

    @Schema(description = "对账渠道")
    private String channel;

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

    @Schema(description = "触发方式：1-定时任务 2-管理端手动")
    private Integer runType;

    @Schema(description = "触发方式名称")
    private String runTypeName;

    @Schema(description = "创建时间")
    private LocalDateTime createTime;
}
