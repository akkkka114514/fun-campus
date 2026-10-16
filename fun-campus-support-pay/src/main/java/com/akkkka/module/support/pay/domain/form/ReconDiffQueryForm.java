package com.akkkka.module.support.pay.domain.form;

import com.akkkka.common.domain.PageParam;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 对账差异 分页查询表单（管理端，按批次查看差异明细）
 *
 * @Author akkkka114514
 * @Date 2026-10-16
 * @Copyright akkkka114514
 */
@Data
@EqualsAndHashCode(callSuper = false)
public class ReconDiffQueryForm extends PageParam {

    @Schema(description = "批次id（必填，按批次查看）")
    private Long batchId;

    @Schema(description = "差异类型：1-渠道有平台无 2-平台有渠道无 3-金额不一致 4-收款商户号不一致")
    private Integer diffType;

    @Schema(description = "处理状态：0-待处理 1-已处理 2-已忽略")
    private Integer handleStatus;

    @Schema(description = "业务单号（精确匹配）")
    private String bizNo;
}
