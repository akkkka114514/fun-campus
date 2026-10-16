package com.akkkka.module.support.pay.domain.dto;

import java.time.LocalDateTime;

import lombok.Data;

/**
 * 渠道账单条目（对账输入）
 * <p>
 * 渠道侧账本的最小记账单位，由渠道实现类通过 PaymentChannel#downloadBill 提供：
 * mock 渠道从 channel_bill 表读取，真实渠道对接时替换为「下载对账单文件 → 解析」
 * <p>
 * bizType + bizNo 是渠道账单与平台凭证的匹配键；tradeTime 为渠道侧交易完成时间，
 * 渠道按日提供账单，平台以此圈定对账窗口
 *
 * @Author akkkka114514
 * @Date 2026-10-16
 * @Copyright akkkka114514
 */
@Data
public class ChannelBillDTO {

    /**
     * 渠道流水号
     */
    private String channelBillNo;

    /**
     * 业务类型：1-支付 2-退款 3-打款
     */
    private Integer bizType;

    /**
     * 商户单号（支付=订单号；退款=退款单号；打款=打款单号）
     */
    private String bizNo;

    /**
     * 收款商户号（渠道侧记录）
     */
    private String payeeAccountNo;

    /**
     * 金额（分）
     */
    private Integer amountFen;

    /**
     * 渠道标识
     */
    private String channel;

    /**
     * 渠道侧交易完成时间
     */
    private LocalDateTime tradeTime;
}
