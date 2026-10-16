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
 * 记账凭证 实体类（复式记账：一笔资金业务一条凭证）
 * <p>
 * - 凭证与业务单号一一对应（uk_biz = biz_type + biz_no），重复回调/重放不会重复记账；
 * - biz_time 取渠道侧交易时间（回调携带，缺失时兜底入账时间），保证与渠道账单按日对账口径一致；
 * - 凭证下挂两条分录（借/贷各一），完整性由服务层借贷平衡校验保证
 *
 * @Author akkkka114514
 * @Date 2026-10-16
 * @Copyright akkkka114514
 */
@Data
@TableName("ledger_voucher")
public class LedgerVoucherEntity {

    /**
     * 主键
     */
    @TableId(type = IdType.AUTO)
    private Long id;

    /**
     * 凭证号
     */
    private String voucherNo;

    /**
     * 业务类型：1-支付入账 2-退款出账
     */
    private PayBizTypeEnum bizType;

    /**
     * 业务单号（支付=订单号；退款=退款单号）
     */
    private String bizNo;

    /**
     * 关联订单号
     */
    private String orderNo;

    /**
     * 收款商户号
     */
    private String payeeAccountNo;

    /**
     * 金额（分）
     */
    private Integer amountFen;

    /**
     * 渠道单号（支付=渠道支付单号；退款=渠道退款单号）
     */
    private String channelOrderNo;

    /**
     * 业务发生时间（渠道侧交易时间）
     */
    private LocalDateTime bizTime;

    /**
     * 备注
     */
    private String remark;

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
