package com.akkkka.module.support.pay.constant;

import com.baomidou.mybatisplus.annotation.EnumValue;

import lombok.AllArgsConstructor;
import lombok.Getter;

/**
 * 打款触发方式
 * <p>
 * 定时任务每日凌晨将各主体「主体待结算」正余额自动打款出账（对账完成后运行）；
 * 管理端可在「打款管理」页对指定主体手动发起（补打/提前结算场景）
 * <p>
 * 数据库 tinyint 映射，必须使用 @EnumValue
 *
 * @Author akkkka114514
 * @Date 2026-10-16
 * @Copyright akkkka114514
 */
@Getter
@AllArgsConstructor
public enum PayoutRunTypeEnum {

    SCHEDULED(1, "定时任务"),
    MANUAL(2, "管理端手动");

    @EnumValue
    private final int code;

    private final String label;

    public static PayoutRunTypeEnum fromCode(Integer code) {
        if (code == null) {
            return null;
        }
        for (PayoutRunTypeEnum runType : values()) {
            if (runType.code == code) {
                return runType;
            }
        }
        return null;
    }
}
