package com.akkkka.module.support.pay.constant;

import com.baomidou.mybatisplus.annotation.EnumValue;

import lombok.AllArgsConstructor;
import lombok.Getter;

/**
 * 记账分录方向（复式记账：有借必有贷，借贷必相等）
 * <p>
 * 数据库 tinyint 映射，必须使用 @EnumValue
 *
 * @Author akkkka114514
 * @Date 2026-10-16
 * @Copyright akkkka114514
 */
@Getter
@AllArgsConstructor
public enum LedgerDirectionEnum {

    DEBIT(1, "借"),
    CREDIT(2, "贷");

    @EnumValue
    private final int code;

    private final String label;

    public static LedgerDirectionEnum fromCode(Integer code) {
        if (code == null) {
            return null;
        }
        for (LedgerDirectionEnum direction : values()) {
            if (direction.code == code) {
                return direction;
            }
        }
        return null;
    }
}
