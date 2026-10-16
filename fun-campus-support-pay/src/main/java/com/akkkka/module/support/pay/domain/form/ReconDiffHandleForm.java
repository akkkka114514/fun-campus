package com.akkkka.module.support.pay.domain.form;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 对账差异处理表单（管理端：已处理 / 已忽略 + 备注留痕）
 *
 * @Author akkkka114514
 * @Date 2026-10-16
 * @Copyright akkkka114514
 */
@Data
public class ReconDiffHandleForm {

    @Schema(description = "差异id")
    @NotNull(message = "差异id不能为空")
    private Long diffId;

    @Schema(description = "处理动作：1-已处理 2-已忽略")
    @NotNull(message = "处理动作不能为空")
    private Integer handleStatus;

    @Schema(description = "处理备注（必填留痕）")
    @NotNull(message = "处理备注不能为空")
    @Size(max = 200, message = "处理备注最多200字符")
    private String handleRemark;
}
