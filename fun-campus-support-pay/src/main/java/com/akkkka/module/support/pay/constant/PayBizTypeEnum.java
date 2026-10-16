package com.akkkka.module.support.pay.constant;

import com.baomidou.mybatisplus.annotation.EnumValue;

import lombok.AllArgsConstructor;
import lombok.Getter;

/**
 * 资金业务类型（记账凭证 / 对账可比对的最小业务单位）
 * <p>
 * 支付与退款是两条独立的资金流，单号空间不同（订单号 / 退款单号），
 * 因此记账凭证与渠道账单都以「bizType + bizNo」作为唯一业务键：
 * 记账幂等的唯一索引、对账逐笔匹配的匹配键，都用它
 * <p>
 * 数据库 tinyint 映射，必须使用 @EnumValue
 *
 * @Author akkkka114514
 * @Date 2026-10-16
 * @Copyright akkkka114514
 */
@Getter
@AllArgsConstructor
public enum PayBizTypeEnum {

    PAY(1, "支付入账"),
    REFUND(2, "退款出账"),
    PAYOUT(3, "打款出账");

    @EnumValue
    private final int code;

    private final String label;

    public static PayBizTypeEnum fromCode(Integer code) {
        if (code == null) {
            return null;
        }
        for (PayBizTypeEnum bizType : values()) {
            if (bizType.code == code) {
                return bizType;
            }
        }
        return null;
    }
}
