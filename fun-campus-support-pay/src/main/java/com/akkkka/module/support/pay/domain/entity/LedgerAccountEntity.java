package com.akkkka.module.support.pay.domain.entity;

import java.time.LocalDateTime;

import com.akkkka.module.support.pay.constant.LedgerSubjectEnum;
import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import lombok.Data;

/**
 * 记账账户 实体类（复式记账：科目 × 收款商户号维度）
 * <p>
 * 每个「科目 + 收款商户号」组合一个账户，首次记账时自动开户（并发开户靠唯一索引兜底）；
 * 每次分录过账原子累计借方/贷方发生额并按余额方向增减 balance_fen：
 * 资产类（渠道在途）借方余额、负债类（主体待结算）贷方余额
 *
 * @Author akkkka114514
 * @Date 2026-10-16
 * @Copyright akkkka114514
 */
@Data
@TableName("ledger_account")
public class LedgerAccountEntity {

    /**
     * 主键
     */
    @TableId(type = IdType.AUTO)
    private Long id;

    /**
     * 科目代码：CHANNEL_IN_TRANSIT-渠道在途资金(资产) PAYEE_PAYABLE-主体待结算(负债)
     */
    private LedgerSubjectEnum subjectCode;

    /**
     * 收款商户号（账户子户维度，与真实渠道 mch_id 一致）
     */
    private String payeeAccountNo;

    /**
     * 借方发生额累计（分）
     */
    private Long debitTotalFen;

    /**
     * 贷方发生额累计（分）
     */
    private Long creditTotalFen;

    /**
     * 余额（分，按科目余额方向为正：资产=借-贷 负债=贷-借）
     */
    private Long balanceFen;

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
