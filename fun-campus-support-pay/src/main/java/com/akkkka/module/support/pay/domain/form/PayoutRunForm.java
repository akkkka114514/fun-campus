package com.akkkka.module.support.pay.domain.form;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

/**
 * 打款发起表单（管理端手动打款）
 *
 * @Author akkkka114514
 * @Date 2026-10-16
 * @Copyright akkkka114514
 */
@Data
public class PayoutRunForm {

    @NotBlank(message = "收款商户号不能为空")
    @Schema(description = "收款商户号（主体子户）")
    private String payeeAccountNo;

    @Positive(message = "打款金额必须大于 0")
    @Schema(description = "打款金额（分）；不填=按可结算余额全额打款")
    private Integer amountFen;
}
