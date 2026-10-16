package com.akkkka.module.support.pay.constant;

import com.baomidou.mybatisplus.annotation.EnumValue;

import lombok.AllArgsConstructor;
import lombok.Getter;

/**
 * 打款单状态
 * <p>
 * 打款单生命周期：打款中（渠道已受理，等待异步结果）→ 成功 / 失败；
 * 仅「打款中」可流转，重复回调/失败重投靠状态机幂等；
 * 打款失败不动账（资金仍在渠道/主体待结算余额中），可重新发起新一轮打款
 * <p>
 * 数据库 tinyint 映射，必须使用 @EnumValue
 *
 * @Author akkkka114514
 * @Date 2026-10-16
 * @Copyright akkkka114514
 */
@Getter
@AllArgsConstructor
public enum PayoutStatusEnum {

    PROCESSING(1, "打款中"),
    SUCCESS(2, "打款成功"),
    FAILED(3, "打款失败");

    @EnumValue
    private final int code;

    private final String label;

    public static PayoutStatusEnum fromCode(Integer code) {
        if (code == null) {
            return null;
        }
        for (PayoutStatusEnum status : values()) {
            if (status.code == code) {
                return status;
            }
        }
        return null;
    }
}
