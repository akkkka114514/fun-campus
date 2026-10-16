package com.akkkka.module.support.pay.dao;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Update;

import com.akkkka.module.support.pay.domain.entity.LedgerAccountEntity;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;

/**
 * 记账账户 Dao
 *
 * @Author akkkka114514
 * @Date 2026-10-16
 * @Copyright akkkka114514
 */
@Mapper
public interface LedgerAccountDao extends BaseMapper<LedgerAccountEntity> {

    /**
     * 分录过账：原子累计借方/贷方发生额并更新余额
     * <p>
     * balanceDeltaFen 由服务层按科目余额方向算好（分录方向与余额方向同向为增、反向为减），
     * SQL 层用自增表达式避免「读-改-写」竞态，并发记账不会写坏余额
     *
     * @param accountId       账户id
     * @param debitFen        本次借方发生额（非借方传 0）
     * @param creditFen       本次贷方发生额（非贷方传 0）
     * @param balanceDeltaFen 余额变动（可负，按科目余额方向口径）
     * @return 影响行数（0=账户不存在）
     */
    @Update("UPDATE ledger_account SET debit_total_fen = debit_total_fen + #{debitFen}, "
            + "credit_total_fen = credit_total_fen + #{creditFen}, "
            + "balance_fen = balance_fen + #{balanceDeltaFen} "
            + "WHERE id = #{accountId}")
    int applyEntry(@Param("accountId") Long accountId,
                   @Param("debitFen") long debitFen,
                   @Param("creditFen") long creditFen,
                   @Param("balanceDeltaFen") long balanceDeltaFen);
}
