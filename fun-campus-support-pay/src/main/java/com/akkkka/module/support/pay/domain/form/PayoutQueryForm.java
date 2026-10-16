package com.akkkka.module.support.pay.domain.form;

import java.time.LocalDateTime;

import com.akkkka.common.domain.PageParam;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 打款单 分页查询表单（管理端）
 *
 * @Author akkkka114514
 * @Date 2026-10-16
 * @Copyright akkkka114514
 */
@Data
@EqualsAndHashCode(callSuper = false)
public class PayoutQueryForm extends PageParam {

    @Schema(description = "打款单号（精确匹配）")
    private String payoutNo;

    @Schema(description = "收款商户号（精确匹配）")
    private String payeeAccountNo;

    @Schema(description = "状态：1-打款中 2-打款成功 3-打款失败")
    private Integer status;

    @Schema(description = "触发方式：1-定时任务 2-管理端手动")
    private Integer runType;

    @Schema(description = "发起时间起")
    private LocalDateTime beginTime;

    @Schema(description = "发起时间止")
    private LocalDateTime endTime;
}
