package com.akkkka.module.support.pay.manager;

import java.util.List;

import org.springframework.stereotype.Service;

import com.akkkka.module.support.pay.constant.LedgerSubjectEnum;
import com.akkkka.module.support.pay.dao.LedgerAccountDao;
import com.akkkka.module.support.pay.domain.entity.LedgerAccountEntity;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;

/**
 * 记账账户 Manager
 *
 * @Author akkkka114514
 * @Date 2026-10-16
 * @Copyright akkkka114514
 */
@Service
public class LedgerAccountManager extends ServiceImpl<LedgerAccountDao, LedgerAccountEntity> {

    /**
     * 按科目 + 收款商户号查询账户（未删除）
     */
    public LedgerAccountEntity getBySubjectAndPayee(LedgerSubjectEnum subjectCode, String payeeAccountNo) {
        return this.getOne(
                new LambdaQueryWrapper<LedgerAccountEntity>()
                        .eq(LedgerAccountEntity::getSubjectCode, subjectCode)
                        .eq(LedgerAccountEntity::getPayeeAccountNo, payeeAccountNo)
                        .eq(LedgerAccountEntity::getDeletedFlag, false)
        );
    }

    /**
     * 查询全部账户（按科目与商户号排序，管理端账户列表使用）
     */
    public List<LedgerAccountEntity> listAll() {
        return this.list(
                new LambdaQueryWrapper<LedgerAccountEntity>()
                        .eq(LedgerAccountEntity::getDeletedFlag, false)
                        .orderByAsc(LedgerAccountEntity::getSubjectCode)
                        .orderByAsc(LedgerAccountEntity::getPayeeAccountNo)
        );
    }
}
