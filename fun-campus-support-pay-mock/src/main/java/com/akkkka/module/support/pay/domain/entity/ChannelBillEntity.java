package com.akkkka.module.support.pay.domain.entity;

import java.time.LocalDateTime;

import com.akkkka.module.support.pay.constant.PayBizTypeEnum;
import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import lombok.Data;

/**
 * 渠道账单流水 实体类（渠道侧账本，mock 渠道落库实现）
 * <p>
 * 真实渠道的对账单由渠道日终生成、平台下载；mock 渠道在「渠道受理支付/退款/打款」的
 * 时刻即写入本表（bill_no 取渠道流水号，uk_bill_no 防重复），
 * 等价于渠道侧账本，供对账服务通过 PaymentChannel#downloadBill 读取
 * <p>
 * trade_time 为渠道侧交易完成时间：支付取渠道簿 payTime、退款取受理时刻、打款取受理时刻，
 * 与平台凭证 biz_time（回调携带的渠道时间）同口径，跨日不会误报差异
 *
 * @Author akkkka114514
 * @Date 2026-10-16
 * @Copyright akkkka114514
 */
@Data
@TableName("channel_bill")
public class ChannelBillEntity {

    /**
     * 主键
     */
    @TableId(type = IdType.AUTO)
    private Long id;

    /**
     * 渠道流水号（支付=MOCKPAY+订单号；退款=MOCKRF+退款单号；打款=MOCKPO+打款单号）
     */
    private String billNo;

    /**
     * 业务类型：1-支付 2-退款 3-打款
     */
    private PayBizTypeEnum bizType;

    /**
     * 商户单号（支付=订单号；退款=退款单号；打款=打款单号）
     */
    private String bizNo;

    /**
     * 收款商户号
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

    /**
     * 创建时间
     */
    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createTime;

    /**
     * 修改时间
     */
    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updateTime;

    /**
     * 是否已删除
     */
    private Boolean deletedFlag;
}
