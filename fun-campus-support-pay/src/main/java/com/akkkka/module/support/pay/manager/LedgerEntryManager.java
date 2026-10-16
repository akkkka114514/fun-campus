package com.akkkka.module.support.pay.manager;

import java.util.List;

import org.springframework.stereotype.Service;

import com.akkkka.module.support.pay.dao.LedgerEntryDao;
import com.akkkka.module.support.pay.domain.entity.LedgerEntryEntity;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;

/**
 * 记账分录 Manager
 *
 * @Author akkkka114514
 * @Date 2026-10-16
 * @Copyright akkkka114514
 */
@Service
public class LedgerEntryManager extends ServiceImpl<LedgerEntryDao, LedgerEntryEntity> {

    /**
     * 查询凭证下的全部分录（按借贷展示顺序：先借后贷）
     */
    public List<LedgerEntryEntity> listByVoucherId(Long voucherId) {
        return this.list(
                new LambdaQueryWrapper<LedgerEntryEntity>()
                        .eq(LedgerEntryEntity::getVoucherId, voucherId)
                        .eq(LedgerEntryEntity::getDeletedFlag, false)
                        .orderByAsc(LedgerEntryEntity::getDirection)
                        .orderByAsc(LedgerEntryEntity::getId)
        );
    }
}
