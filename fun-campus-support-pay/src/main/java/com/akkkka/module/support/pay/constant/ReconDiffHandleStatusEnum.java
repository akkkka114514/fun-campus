package com.akkkka.module.support.pay.constant;

import com.baomidou.mybatisplus.annotation.EnumValue;

import lombok.AllArgsConstructor;
import lombok.Getter;

/**
 * 对账差异处理状态
 * <p>
 * 差异人工处理闭环：待处理 → 已处理（确认差异并已线下处置）/ 已忽略（误报或无需处置），
 * 处理动作带备注与操作人留痕
 * <p>
 * 数据库 tinyint 映射，必须使用 @EnumValue
 *
 * @Author akkkka114514
 * @Date 2026-10-16
 * @Copyright akkkka114514
 */
@Getter
@AllArgsConstructor
public enum ReconDiffHandleStatusEnum {

    PENDING(0, "待处理"),
    HANDLED(1, "已处理"),
    IGNORED(2, "已忽略");

    @EnumValue
    private final int code;

    private final String label;

    public static ReconDiffHandleStatusEnum fromCode(Integer code) {
        if (code == null) {
            return null;
        }
        for (ReconDiffHandleStatusEnum status : values()) {
            if (status.code == code) {
                return status;
            }
        }
        return null;
    }
}
