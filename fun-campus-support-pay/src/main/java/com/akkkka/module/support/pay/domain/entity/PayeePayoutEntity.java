package com.akkkka.module.support.pay.domain.entity;

import java.time.LocalDateTime;

import com.akkkka.module.support.pay.constant.PayoutRunTypeEnum;
import com.akkkka.module.support.pay.constant.PayoutStatusEnum;
import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import lombok.Data;

/**
 * 打款单 实体类（结算出款：把平台代收的钱按主体打款出账）
 * <p>
 * 资金闭环的最后一环：支付成功记「借渠道在途/贷主体待结算」后，钱在渠道侧、
 * 平台欠主体；打款成功记「借主体待结算/贷渠道在途」完成负债清偿与资产提出。
 * 不做打款则「主体待结算」永远无法清偿、主体实际拿不到钱
 * <p>
 * 防超打：uk_pending_key 唯一索引——打款中单据 pending_key=收款商户号（终态置 NULL，
 * MySQL 唯一索引不约束 NULL，等价于部分唯一索引），同一主体同时仅一笔在途打款；
 * 金额上限校验基于「主体待结算」账户余额（已支付 - 已退款 - 已打款）
 * <p>
 * 打款结果以渠道异步回调为准：受理成功不代表到账，成功回调才记账
 *
 * @Author akkkka114514
 * @Date 2026-10-16
 * @Copyright akkkka114514
 */
@Data
@TableName("payee_payout")
public class PayeePayoutEntity {

    /**
     * 主键
     */
    @TableId(type = IdType.AUTO)
    private Long id;

    /**
     * 打款单号（业务单号：记账幂等键 / 对账匹配键）
     */
    private String payoutNo;

    /**
     * 收款商户号（主体子户）
     */
    private String payeeAccountNo;

    /**
     * 收款主体名称（发起时快照，展示用）
     */
    private String payeeName;

    /**
     * 打款金额（分）
     */
    private Integer amountFen;

    /**
     * 状态：1-打款中 2-打款成功 3-打款失败
     */
    private PayoutStatusEnum status;

    /**
     * 渠道打款单号（受理后回写）
     */
    private String channelPayoutNo;

    /**
     * 打款防重键（打款中=收款商户号，终态置 NULL；唯一索引防同主体并发多笔在途打款）
     */
    private String pendingKey;

    /**
     * 触发方式：1-定时任务 2-管理端手动
     */
    private PayoutRunTypeEnum runType;

    /**
     * 失败原因（受理失败 / 渠道失败回调）
     */
    private String failReason;

    /**
     * 打款完成时间（渠道侧）
     */
    private LocalDateTime finishTime;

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
