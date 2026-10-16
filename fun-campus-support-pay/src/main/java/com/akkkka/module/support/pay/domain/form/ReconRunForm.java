package com.akkkka.module.support.pay.domain.form;

import java.time.LocalDate;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

/**
 * 手动对账表单（管理端指定日期补对）
 *
 * @Author akkkka114514
 * @Date 2026-10-16
 * @Copyright akkkka114514
 */
@Data
public class ReconRunForm {

    @Schema(description = "对账日期（必填，不允许晚于今天）")
    @NotNull(message = "对账日期不能为空")
    private LocalDate billDate;
}
