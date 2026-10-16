package com.akkkka.module.support.pay.domain.form;

import java.time.LocalDateTime;

import com.akkkka.common.domain.PageParam;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 记账凭证 分页查询表单（管理端）
 *
 * @Author akkkka114514
 * @Date 2026-10-16
 * @Copyright akkkka114514
 */
@Data
@EqualsAndHashCode(callSuper = false)
public class LedgerVoucherQueryForm extends PageParam {

    @Schema(description = "业务类型：1-支付入账 2-退款出账")
    private Integer bizType;

    @Schema(description = "业务单号（订单号/退款单号，精确匹配）")
    private String bizNo;

    @Schema(description = "关联订单号（精确匹配）")
    private String orderNo;

    @Schema(description = "收款商户号")
    private String payeeAccountNo;

    @Schema(description = "业务发生时间起")
    private LocalDateTime beginBizTime;

    @Schema(description = "业务发生时间止")
    private LocalDateTime endBizTime;
}
