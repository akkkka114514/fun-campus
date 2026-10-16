package com.akkkka.module.support.pay.constant;

import com.baomidou.mybatisplus.annotation.EnumValue;

import lombok.AllArgsConstructor;
import lombok.Getter;

/**
 * 对账差异类型
 * <p>
 * 逐笔比对「平台凭证 vs 渠道账单」产生的四类差异：
 * 1/2 是存在性差异（单边账），3/4 是同一笔业务的属性差异——
 * 金额不一致意味着资损风险最高，商户号不一致意味着串户
 * <p>
 * 数据库 tinyint 映射，必须使用 @EnumValue
 *
 * @Author akkkka114514
 * @Date 2026-10-16
 * @Copyright akkkka114514
 */
@Getter
@AllArgsConstructor
public enum ReconDiffTypeEnum {

    CHANNEL_ONLY(1, "渠道有平台无"),
    PLATFORM_ONLY(2, "平台有渠道无"),
    AMOUNT_MISMATCH(3, "金额不一致"),
    PAYEE_MISMATCH(4, "收款商户号不一致");

    @EnumValue
    private final int code;

    private final String label;

    public static ReconDiffTypeEnum fromCode(Integer code) {
        if (code == null) {
            return null;
        }
        for (ReconDiffTypeEnum diffType : values()) {
            if (diffType.code == code) {
                return diffType;
            }
        }
        return null;
    }
}
