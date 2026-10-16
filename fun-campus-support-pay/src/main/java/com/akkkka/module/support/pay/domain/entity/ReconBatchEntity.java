package com.akkkka.module.support.pay.domain.entity;

import java.time.LocalDate;
import java.time.LocalDateTime;

import com.akkkka.module.support.pay.constant.ReconBatchStatusEnum;
import com.akkkka.module.support.pay.constant.ReconRunTypeEnum;
import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import lombok.Data;

/**
 * 对账批次 实体类（每次触发对账生成一个批次）
 * <p>
 * - 平台侧汇总：platform_count / platform_amount_fen 取自 ledger_voucher（按 biz_time 圈日）；
 * - 渠道侧汇总：channel_count / channel_amount_fen 取自渠道账单（渠道实现类提供）；
 * - diff_count 为逐笔比对出的差异笔数，status 随差异处理进度流转（有差异 → 差异已处理）
 * <p>
 * 同一日期允许重复对账（补对场景），uk_batch_no 保证批次号唯一可追溯
 *
 * @Author akkkka114514
 * @Date 2026-10-16
 * @Copyright akkkka114514
 */
@Data
@TableName("recon_batch")
public class ReconBatchEntity {

    /**
     * 主键
     */
    @TableId(type = IdType.AUTO)
    private Long id;

    /**
     * 批次号
     */
    private String batchNo;

    /**
     * 对账渠道
     */
    private String channel;

    /**
     * 对账日期（渠道账单日）
     */
    private LocalDate billDate;

    /**
     * 平台账笔数
     */
    private Integer platformCount;

    /**
     * 平台账金额合计（分）
     */
    private Long platformAmountFen;

    /**
     * 渠道账笔数
     */
    private Integer channelCount;

    /**
     * 渠道账金额合计（分）
     */
    private Long channelAmountFen;

    /**
     * 差异笔数
     */
    private Integer diffCount;

    /**
     * 状态：1-对平 2-有差异 3-差异已处理
     */
    private ReconBatchStatusEnum status;

    /**
     * 触发方式：1-定时任务 2-管理端手动
     */
    private ReconRunTypeEnum runType;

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
