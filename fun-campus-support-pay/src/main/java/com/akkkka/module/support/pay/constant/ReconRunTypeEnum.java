package com.akkkka.module.support.pay.constant;

import com.baomidou.mybatisplus.annotation.EnumValue;

import lombok.AllArgsConstructor;
import lombok.Getter;

/**
 * 对账触发方式
 * <p>
 * 定时任务每日凌晨自动对昨日账；管理端可手动指定日期补对（渠道账单补拉、历史差异复查场景），
 * 同一日期允许重复对账，每次生成独立批次，追溯不受影响
 * <p>
 * 数据库 tinyint 映射，必须使用 @EnumValue
 *
 * @Author akkkka114514
 * @Date 2026-10-16
 * @Copyright akkkka114514
 */
@Getter
@AllArgsConstructor
public enum ReconRunTypeEnum {

    SCHEDULED(1, "定时任务"),
    MANUAL(2, "管理端手动");

    @EnumValue
    private final int code;

    private final String label;

    public static ReconRunTypeEnum fromCode(Integer code) {
        if (code == null) {
            return null;
        }
        for (ReconRunTypeEnum runType : values()) {
            if (runType.code == code) {
                return runType;
            }
        }
        return null;
    }
}
