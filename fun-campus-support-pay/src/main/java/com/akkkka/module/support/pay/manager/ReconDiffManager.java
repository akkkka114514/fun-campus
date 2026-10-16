package com.akkkka.module.support.pay.manager;

import java.time.LocalDateTime;
import java.util.List;

import org.springframework.stereotype.Service;

import com.akkkka.module.support.pay.constant.ReconDiffHandleStatusEnum;
import com.akkkka.module.support.pay.dao.ReconDiffDao;
import com.akkkka.module.support.pay.domain.entity.ReconDiffEntity;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;

/**
 * 对账差异明细 Manager
 *
 * @Author akkkka114514
 * @Date 2026-10-16
 * @Copyright akkkka114514
 */
@Service
public class ReconDiffManager extends ServiceImpl<ReconDiffDao, ReconDiffEntity> {

    /**
     * 批次下的全部差异
     */
    public List<ReconDiffEntity> listByBatchId(Long batchId) {
        return this.list(
                new LambdaQueryWrapper<ReconDiffEntity>()
                        .eq(ReconDiffEntity::getBatchId, batchId)
                        .eq(ReconDiffEntity::getDeletedFlag, false)
                        .orderByAsc(ReconDiffEntity::getId)
        );
    }

    /**
     * 统计批次下未处理差异数（批次状态流转判定：0 笔待处理 → 差异已处理）
     */
    public long countPendingByBatchId(Long batchId) {
        return this.count(
                new LambdaQueryWrapper<ReconDiffEntity>()
                        .eq(ReconDiffEntity::getBatchId, batchId)
                        .eq(ReconDiffEntity::getHandleStatus, ReconDiffHandleStatusEnum.PENDING)
                        .eq(ReconDiffEntity::getDeletedFlag, false)
        );
    }

    /**
     * CAS 处理差异：仅「待处理」状态可流转（防并发重复处理/重复忽略）
     *
     * @return false=差异不存在或非待处理状态
     */
    public boolean handleCas(Long diffId, ReconDiffHandleStatusEnum targetStatus, String remark, Long handleBy) {
        LambdaUpdateWrapper<ReconDiffEntity> wrapper = new LambdaUpdateWrapper<ReconDiffEntity>()
                .eq(ReconDiffEntity::getId, diffId)
                .eq(ReconDiffEntity::getHandleStatus, ReconDiffHandleStatusEnum.PENDING)
                .eq(ReconDiffEntity::getDeletedFlag, false)
                .set(ReconDiffEntity::getHandleStatus, targetStatus)
                .set(ReconDiffEntity::getHandleRemark, remark)
                .set(ReconDiffEntity::getHandleTime, LocalDateTime.now())
                .set(ReconDiffEntity::getHandleBy, handleBy);
        return this.update(wrapper);
    }
}
