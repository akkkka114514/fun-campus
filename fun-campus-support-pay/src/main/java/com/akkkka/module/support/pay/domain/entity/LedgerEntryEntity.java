package com.akkkka.module.support.pay.domain.entity;

import java.time.LocalDateTime;

import com.akkkka.module.support.pay.constant.LedgerDirectionEnum;
import com.akkkka.module.support.pay.constant.LedgerSubjectEnum;
import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import lombok.Data;

/**
 * 记账分录 实体类（复式记账：一条凭证下借/贷两条分录）
 * <p>
 * 分录是账户余额的唯一来源：每条分录过账到对应账户（原子累计发生额 + 增减余额）；
 * 科目代码与商户号冗余存储，账户明细可脱离账户表直接追溯
 *
 * @Author akkkka114514
 * @Date 2026-10-16
 * @Copyright akkkka114514
 */
@Data
@TableName("ledger_entry")
public class LedgerEntryEntity {

    /**
     * 主键
     */
    @TableId(type = IdType.AUTO)
    private Long id;

    /**
     * 凭证id
     */
    private Long voucherId;

    /**
     * 凭证号
     */
    private String voucherNo;

    /**
     * 记账账户id
     */
    private Long accountId;

    /**
     * 科目代码
     */
    private LedgerSubjectEnum subjectCode;

    /**
     * 收款商户号
     */
    private String payeeAccountNo;

    /**
     * 方向：1-借 2-贷
     */
    private LedgerDirectionEnum direction;

    /**
     * 金额（分）
     */
    private Integer amountFen;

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
