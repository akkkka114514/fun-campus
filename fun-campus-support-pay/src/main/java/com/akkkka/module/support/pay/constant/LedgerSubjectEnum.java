package com.akkkka.module.support.pay.constant;

import com.baomidou.mybatisplus.annotation.EnumValue;

import lombok.AllArgsConstructor;
import lombok.Getter;

/**
 * 记账科目（复式记账账户体系的科目集）
 * <p>
 * 校园活动的钱是平台替主体代收的，两个科目即可刻画整条资金链路：
 * - 渠道在途资金（资产类）：已收取、尚在渠道侧待结算的钱（借增贷减）；
 * - 主体待结算（负债类）：平台代收、应结算给活动归属主体的钱（贷增借减）。
 * <p>
 * 支付成功：借「渠道在途资金」、贷「主体待结算」——钱进了渠道，平台欠主体；
 * 退款成功：借「主体待结算」、贷「渠道在途资金」——反向冲销，钱原路退回；
 * 打款成功：借「主体待结算」、贷「渠道在途资金」——负债清偿 + 资产提出，资金闭环。
 * 每个科目按收款商户号（主体）开子账户，余额方向见 balanceDirection
 * <p>
 * 数据库 varchar 映射科目代码，必须使用 @EnumValue
 *
 * @Author akkkka114514
 * @Date 2026-10-16
 * @Copyright akkkka114514
 */
@Getter
@AllArgsConstructor
public enum LedgerSubjectEnum {

    /**
     * 渠道在途资金（资产类，借方余额）
     */
    CHANNEL_IN_TRANSIT("CHANNEL_IN_TRANSIT", "渠道在途资金", LedgerDirectionEnum.DEBIT),

    /**
     * 主体待结算（负债类，贷方余额）
     */
    PAYEE_PAYABLE("PAYEE_PAYABLE", "主体待结算", LedgerDirectionEnum.CREDIT);

    @EnumValue
    private final String code;

    private final String label;

    /**
     * 科目余额方向：资产类为借方余额，负债类为贷方余额；
     * 分录方向与余额方向同向时余额增加，反向时减少
     */
    private final LedgerDirectionEnum balanceDirection;

    public static LedgerSubjectEnum fromCode(String code) {
        if (code == null) {
            return null;
        }
        for (LedgerSubjectEnum subject : values()) {
            if (subject.code.equals(code)) {
                return subject;
            }
        }
        return null;
    }
}
