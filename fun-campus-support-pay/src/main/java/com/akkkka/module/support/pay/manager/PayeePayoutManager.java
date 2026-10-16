package com.akkkka.module.support.pay.manager;

import java.time.LocalDateTime;
import java.util.List;

import org.springframework.stereotype.Service;

import com.akkkka.module.support.pay.constant.PayoutStatusEnum;
import com.akkkka.module.support.pay.dao.PayeePayoutDao;
import com.akkkka.module.support.pay.domain.entity.PayeePayoutEntity;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;

/**
 * 打款单 Manager
 * <p>
 * 状态流转全部 CAS（仅「打款中」可流转）：重复回调、成功/失败通知乱序，
 * 都靠影响行数判定，谁先成功谁生效；流转即释放 pending_key（置 NULL），
 * 允许该主体发起下一轮打款
 *
 * @Author akkkka114514
 * @Date 2026-10-16
 * @Copyright akkkka114514
 */
@Service
public class PayeePayoutManager extends ServiceImpl<PayeePayoutDao, PayeePayoutEntity> {

    /**
     * 按打款单号查询（未删除）
     */
    public PayeePayoutEntity getByPayoutNo(String payoutNo) {
        return this.getOne(
                new LambdaQueryWrapper<PayeePayoutEntity>()
                        .eq(PayeePayoutEntity::getPayoutNo, payoutNo)
                        .eq(PayeePayoutEntity::getDeletedFlag, false)
        );
    }

    /**
     * 查询主体的「打款中」单据（发起前防重校验：返回非空时拒绝并发发起）
     */
    public PayeePayoutEntity getProcessingByPayee(String payeeAccountNo) {
        return this.getOne(
                new LambdaQueryWrapper<PayeePayoutEntity>()
                        .eq(PayeePayoutEntity::getPayeeAccountNo, payeeAccountNo)
                        .eq(PayeePayoutEntity::getStatus, PayoutStatusEnum.PROCESSING)
                        .eq(PayeePayoutEntity::getDeletedFlag, false)
        );
    }

    /**
     * 全部「打款中」单据（可结算余额列表批量标记，避免逐主体查询）
     */
    public List<PayeePayoutEntity> listProcessing() {
        return this.list(
                new LambdaQueryWrapper<PayeePayoutEntity>()
                        .eq(PayeePayoutEntity::getStatus, PayoutStatusEnum.PROCESSING)
                        .eq(PayeePayoutEntity::getDeletedFlag, false)
        );
    }

    /**
     * CAS 打款成功：仅「打款中」可流转；回写渠道打款单号与完成时间，释放防重键
     *
     * @return false=单据不存在或非打款中（重复回调幂等）
     */
    public boolean markSuccessCas(Long id, String channelPayoutNo, LocalDateTime finishTime) {
        LambdaUpdateWrapper<PayeePayoutEntity> wrapper = new LambdaUpdateWrapper<PayeePayoutEntity>()
                .eq(PayeePayoutEntity::getId, id)
                .eq(PayeePayoutEntity::getStatus, PayoutStatusEnum.PROCESSING)
                .set(PayeePayoutEntity::getStatus, PayoutStatusEnum.SUCCESS)
                .set(PayeePayoutEntity::getChannelPayoutNo, channelPayoutNo)
                .set(PayeePayoutEntity::getFinishTime, finishTime)
                .set(PayeePayoutEntity::getPendingKey, null);
        return this.update(wrapper);
    }

    /**
     * CAS 打款失败：仅「打款中」可流转；记录失败原因，释放防重键（允许重新发起）
     *
     * @return false=单据不存在或非打款中（重复回调幂等）
     */
    public boolean markFailedCas(Long id, String failReason) {
        LambdaUpdateWrapper<PayeePayoutEntity> wrapper = new LambdaUpdateWrapper<PayeePayoutEntity>()
                .eq(PayeePayoutEntity::getId, id)
                .eq(PayeePayoutEntity::getStatus, PayoutStatusEnum.PROCESSING)
                .set(PayeePayoutEntity::getStatus, PayoutStatusEnum.FAILED)
                .set(PayeePayoutEntity::getFailReason, failReason)
                .set(PayeePayoutEntity::getPendingKey, null);
        return this.update(wrapper);
    }
}
