package com.akkkka.module.support.pay.constant;

import com.baomidou.mybatisplus.annotation.EnumValue;

import lombok.AllArgsConstructor;
import lombok.Getter;

/**
 * 对账批次状态
 * <p>
 * 批次生成即定态：无差异直接「对平」；有差异进入「有差异」，
 * 全部差异处理完毕后（已处理/已忽略）流转为「差异已处理」闭环
 * <p>
 * 数据库 tinyint 映射，必须使用 @EnumValue
 *
 * @Author akkkka114514
 * @Date 2026-10-16
 * @Copyright akkkka114514
 */
@Getter
@AllArgsConstructor
public enum ReconBatchStatusEnum {

    BALANCED(1, "对平"),
    HAS_DIFF(2, "有差异"),
    DIFF_HANDLED(3, "差异已处理");

    @EnumValue
    private final int code;

    private final String label;

    public static ReconBatchStatusEnum fromCode(Integer code) {
        if (code == null) {
            return null;
        }
        for (ReconBatchStatusEnum status : values()) {
            if (status.code == code) {
                return status;
            }
        }
        return null;
    }
}
