package com.akkkka.module.support.pay.domain.entity;

import java.time.LocalDate;
import java.time.LocalDateTime;

import com.akkkka.module.support.pay.constant.PayBizTypeEnum;
import com.akkkka.module.support.pay.constant.ReconDiffHandleStatusEnum;
import com.akkkka.module.support.pay.constant.ReconDiffTypeEnum;
import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import lombok.Data;

/**
 * 对账差异明细 实体类（人工处理闭环）
 * <p>
 * 逐笔比对产生的差异落库留痕，单边账只填对应侧金额/商户号（另一侧为 null），
 * 属性差异两侧都填便于对照；处理动作（已处理/已忽略 + 备注 + 操作人）追加在同一行上
 *
 * @Author akkkka114514
 * @Date 2026-10-16
 * @Copyright akkkka114514
 */
@Data
@TableName("recon_diff")
public class ReconDiffEntity {

    /**
     * 主键
     */
    @TableId(type = IdType.AUTO)
    private Long id;

    /**
     * 批次id
     */
    private Long batchId;

    /**
     * 批次号
     */
    private String batchNo;

    /**
     * 对账日期
     */
    private LocalDate billDate;

    /**
     * 差异类型：1-渠道有平台无 2-平台有渠道无 3-金额不一致 4-收款商户号不一致
     */
    private ReconDiffTypeEnum diffType;

    /**
     * 业务类型：1-支付 2-退款
     */
    private PayBizTypeEnum bizType;

    /**
     * 业务单号
     */
    private String bizNo;

    /**
     * 平台金额（分），平台侧缺账时为 null
     */
    private Integer platformAmountFen;

    /**
     * 渠道金额（分），渠道侧缺账时为 null
     */
    private Integer channelAmountFen;

    /**
     * 平台收款商户号，平台侧缺账时为 null
     */
    private String platformPayeeNo;

    /**
     * 渠道收款商户号，渠道侧缺账时为 null
     */
    private String channelPayeeNo;

    /**
     * 渠道流水号
     */
    private String channelBillNo;

    /**
     * 处理状态：0-待处理 1-已处理 2-已忽略
     */
    private ReconDiffHandleStatusEnum handleStatus;

    /**
     * 处理备注
     */
    private String handleRemark;

    /**
     * 处理时间
     */
    private LocalDateTime handleTime;

    /**
     * 处理人（管理端用户id）
     */
    private Long handleBy;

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
