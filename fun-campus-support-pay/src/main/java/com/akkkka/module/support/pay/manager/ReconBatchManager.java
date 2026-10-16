package com.akkkka.module.support.pay.manager;

import java.time.LocalDate;

import org.springframework.stereotype.Service;

import com.akkkka.module.support.pay.dao.ReconBatchDao;
import com.akkkka.module.support.pay.domain.entity.ReconBatchEntity;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;

/**
 * 对账批次 Manager
 *
 * @Author akkkka114514
 * @Date 2026-10-16
 * @Copyright akkkka114514
 */
@Service
public class ReconBatchManager extends ServiceImpl<ReconBatchDao, ReconBatchEntity> {

    /**
     * 按批次号查询（批次号全局唯一可追溯）
     */
    public ReconBatchEntity getByBatchNo(String batchNo) {
        return this.getOne(
                new LambdaQueryWrapper<ReconBatchEntity>()
                        .eq(ReconBatchEntity::getBatchNo, batchNo)
                        .eq(ReconBatchEntity::getDeletedFlag, false)
        );
    }

    /**
     * 查询某渠道某日期的最近一个批次（同日期可重复对账，取最新用于展示判断）
     */
    public ReconBatchEntity getLatestByChannelAndDate(String channel, LocalDate billDate) {
        return this.getOne(
                new LambdaQueryWrapper<ReconBatchEntity>()
                        .eq(ReconBatchEntity::getChannel, channel)
                        .eq(ReconBatchEntity::getBillDate, billDate)
                        .eq(ReconBatchEntity::getDeletedFlag, false)
                        .orderByDesc(ReconBatchEntity::getId)
                        .last("limit 1")
        );
    }
}
