package com.akkkka.module.support.pay.domain.form;

import java.time.LocalDate;

import com.akkkka.common.domain.PageParam;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 对账批次 分页查询表单（管理端）
 *
 * @Author akkkka114514
 * @Date 2026-10-16
 * @Copyright akkkka114514
 */
@Data
@EqualsAndHashCode(callSuper = false)
public class ReconBatchQueryForm extends PageParam {

    @Schema(description = "对账渠道")
    private String channel;

    @Schema(description = "对账日期（精确匹配）")
    private LocalDate billDate;

    @Schema(description = "对账日期起")
    private LocalDate beginDate;

    @Schema(description = "对账日期止")
    private LocalDate endDate;

    @Schema(description = "状态：1-对平 2-有差异 3-差异已处理")
    private Integer status;
}
