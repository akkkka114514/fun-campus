package com.akkkka.module.support.pay.util;

import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

/**
 * 支付支撑域单号生成工具（记账凭证号 / 对账批次号）
 * <p>
 * 规则：前缀 + yyyyMMddHHmmssSSS + 5位随机数，如 VCHP2026101612000012300001；
 * 时间戳保证趋势递增，随机位降低同毫秒并发碰撞概率（与订单号/退款单号生成规则一致）
 *
 * @Author akkkka114514
 * @Date 2026-10-16
 * @Copyright akkkka114514
 */
public class PayNoUtil {

    /**
     * 支付入账凭证号前缀
     */
    public static final String VOUCHER_PAY_PREFIX = "VCHP";

    /**
     * 退款出账凭证号前缀
     */
    public static final String VOUCHER_REFUND_PREFIX = "VCHR";

    /**
     * 打款出账凭证号前缀
     */
    public static final String VOUCHER_PAYOUT_PREFIX = "VCHS";

    /**
     * 打款单号前缀
     */
    public static final String PAYOUT_PREFIX = "PO";

    /**
     * 对账批次号前缀
     */
    public static final String RECON_BATCH_PREFIX = "RBT";

    private static final DateTimeFormatter FORMATTER = DateTimeFormatter.ofPattern("yyyyMMddHHmmssSSS");

    private static final SecureRandom RANDOM = new SecureRandom();

    private PayNoUtil() {
    }

    public static String generate(String prefix) {
        return prefix + LocalDateTime.now().format(FORMATTER)
                + String.format("%05d", RANDOM.nextInt(100000));
    }
}
