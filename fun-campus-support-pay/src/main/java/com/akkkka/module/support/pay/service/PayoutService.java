package com.akkkka.module.support.pay.service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import com.akkkka.common.code.SystemErrorCode;
import com.akkkka.common.code.UserErrorCode;
import com.akkkka.common.domain.PageResult;
import com.akkkka.common.exception.BusinessException;
import com.akkkka.common.util.SmartPageUtil;
import com.akkkka.common.util.SmartStringUtil;
import com.akkkka.module.support.pay.constant.LedgerSubjectEnum;
import com.akkkka.module.support.pay.constant.PayoutRunTypeEnum;
import com.akkkka.module.support.pay.constant.PayoutStatusEnum;
import com.akkkka.module.support.pay.domain.dto.PayoutChannelResult;
import com.akkkka.module.support.pay.domain.dto.PayoutNotifyResult;
import com.akkkka.module.support.pay.domain.entity.LedgerAccountEntity;
import com.akkkka.module.support.pay.domain.entity.PayeeAccountEntity;
import com.akkkka.module.support.pay.domain.entity.PayeePayoutEntity;
import com.akkkka.module.support.pay.domain.form.PayoutQueryForm;
import com.akkkka.module.support.pay.domain.vo.PayoutBalanceVO;
import com.akkkka.module.support.pay.domain.vo.PayoutVO;
import com.akkkka.module.support.pay.manager.LedgerAccountManager;
import com.akkkka.module.support.pay.manager.PayeeAccountManager;
import com.akkkka.module.support.pay.manager.PayeePayoutManager;
import com.akkkka.module.support.pay.util.PayNoUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;

import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * 打款服务（结算出款：把平台代收的钱按主体打款出账，补全资金闭环）
 * <p>
 * 为什么必须有打款：支付成功记「借渠道在途/贷主体待结算」后，若不做打款，
 * 「主体待结算」永远挂着正余额（平台永远欠主体）、「渠道在途资金」永远无法结清
 * （钱一直躺在渠道），主体实际拿不到钱。打款成功记「借主体待结算/贷渠道在途」，
 * 负债清偿 + 资产提出，资金链路才闭环
 * <p>
 * 防超打三层：
 * 1. 金额上限：打款金额 ≤「主体待结算」账户余额（已支付 - 已退款 - 已打款）；
 * 2. 在途互斥：同一主体同时仅一笔「打款中」单据（uk_pending_key 唯一索引 +
 *    发起前查询双重防线，终态释放防重键）；
 * 3. 账随资金动：受理成功不记账（钱还没出去），成功回调 CAS 通过才记账
 * <p>
 * 结果语义：受理成功不代表到账，最终以渠道异步回调为准；
 * 受理阶段失败（调用异常/被渠道拒绝）即标记失败释放防重键；
 * 「受理异常但渠道实际已处理」的掉单场景由对账兜底（渠道账单有/平台无 → 差异告警）
 *
 * @Author akkkka114514
 * @Date 2026-10-16
 * @Copyright akkkka114514
 */
@Slf4j
@Service
@AllArgsConstructor
public class PayoutService {

    private final PayeePayoutManager payoutManager;

    private final PayeeAccountManager payeeAccountManager;

    private final LedgerAccountManager accountManager;

    private final LedgerService ledgerService;

    private final PaymentService paymentService;

    private final TransactionTemplate transactionTemplate;

    // ==================== 打款发起（定时任务 / 管理端手动共用） ====================

    /**
     * 发起打款
     * <p>
     * 流程：主体与可结算余额校验 → 防重校验 → 建单（打款中 + 占防重键）→ 渠道受理
     * → 受理失败标记失败释放防重键；受理成功等待异步回调入账
     *
     * @param payeeAccountNo 收款商户号（主体子户）
     * @param amountFen      打款金额（分）；null=按可结算余额全额打款
     * @param runType        触发方式
     * @return 打款单视图（打款中）
     */
    public PayoutVO runPayout(String payeeAccountNo, Integer amountFen, PayoutRunTypeEnum runType) {
        PayeeAccountEntity payee = payeeAccountManager.getByPayeeNo(payeeAccountNo);
        if (payee == null) {
            throw new BusinessException(UserErrorCode.PARAM_ERROR, "收款主体不存在");
        }
        long balance = payableBalance(payeeAccountNo);
        if (balance <= 0) {
            throw new BusinessException(UserErrorCode.PARAM_ERROR, "该主体无可结算余额");
        }
        if (amountFen != null && amountFen > balance) {
            throw new BusinessException(UserErrorCode.PARAM_ERROR, "打款金额超过可结算余额（可结算 " + balance + " 分）");
        }
        int amount = amountFen == null ? (int) balance : amountFen;

        // 防重校验（友好提示）：同主体在途打款仅一笔，并发场景由 uk_pending_key 唯一索引兜底
        if (payoutManager.getProcessingByPayee(payeeAccountNo) != null) {
            throw new BusinessException(UserErrorCode.PARAM_ERROR, "该主体存在打款中单据，请等待完成后再发起");
        }

        PayeePayoutEntity payout = buildPayout(payee, amount, runType);
        try {
            payoutManager.save(payout);
        } catch (DuplicateKeyException e) {
            // 并发发起被唯一索引拦截：保持"同主体同时仅一笔在途打款"的强约束
            throw new BusinessException(UserErrorCode.PARAM_ERROR, "该主体存在打款中单据，请等待完成后再发起");
        }
        log.info("打款单已创建：payoutNo:{}，商户号:{}，amountFen:{}，触发方式:{}",
                payout.getPayoutNo(), payeeAccountNo, amount, runType.getLabel());

        // 渠道受理：同步调用（受理成功不代表到账，最终以异步回调为准）
        PayoutChannelResult result;
        try {
            result = paymentService.payout(payout);
        } catch (Exception e) {
            markFailedOnAccept(payout.getId(), "渠道调用异常：" + e.getMessage());
            throw new BusinessException(SystemErrorCode.SYSTEM_ERROR, "渠道打款受理失败，请稍后重试");
        }
        if (result == null || !result.isAccepted()) {
            String reason = result == null ? "渠道无应答" : Objects.toString(result.getFailReason(), "原因未知");
            markFailedOnAccept(payout.getId(), "渠道受理失败：" + reason);
            throw new BusinessException(SystemErrorCode.SYSTEM_ERROR, "渠道打款受理失败：" + reason);
        }
        // 受理成功：回写渠道打款单号（打款单保持「打款中」，等待异步回调流转）
        payout.setChannelPayoutNo(result.getChannelPayoutNo());
        payoutManager.update(new LambdaUpdateWrapper<PayeePayoutEntity>()
                .eq(PayeePayoutEntity::getId, payout.getId())
                .set(PayeePayoutEntity::getChannelPayoutNo, result.getChannelPayoutNo()));
        log.info("渠道已受理打款：payoutNo:{}，channelPayoutNo:{}，等待异步回调入账",
                payout.getPayoutNo(), result.getChannelPayoutNo());
        return toPayoutVO(payout);
    }

    /**
     * 受理阶段失败：打款单 打款中→失败，释放防重键（允许重新发起），不动账
     */
    private void markFailedOnAccept(Long payoutId, String reason) {
        if (payoutManager.markFailedCas(payoutId, reason)) {
            log.warn("打款受理失败，打款单已标记失败：payoutId:{}，原因:{}", payoutId, reason);
        }
    }

    // ==================== 打款结果回调（mock 与真实渠道统一入口） ====================

    /**
     * 处理打款回调
     * <p>
     * 成功：CAS（打款中→成功）+ 记账（借主体待结算/贷渠道在途），同一事务——
     * 记账失败异常回滚整单，让渠道重投；失败：CAS（打款中→失败）释放防重键，不动账；
     * 重复/乱序回调：CAS 失败即幂等返回
     */
    public void handlePayoutNotify(PayoutNotifyResult notifyResult) {
        if (notifyResult.getPayoutNo() == null) {
            log.warn("打款回调缺少打款单号，忽略");
            return;
        }
        PayeePayoutEntity payout = payoutManager.getByPayoutNo(notifyResult.getPayoutNo());
        if (payout == null) {
            log.error("打款回调打款单不存在：payoutNo:{}", notifyResult.getPayoutNo());
            return;
        }
        if (!notifyResult.isSuccess()) {
            // 渠道打款失败：打款单 打款中→失败（释放防重键，可重新发起），不动账（钱仍在渠道）
            String failReason = Objects.toString(notifyResult.getFailReason(), "渠道打款失败");
            if (payoutManager.markFailedCas(payout.getId(), failReason)) {
                log.info("打款失败回调处理完成：payoutNo:{}，原因:{}", payout.getPayoutNo(), failReason);
            } else {
                log.info("打款回调重复到达，打款单已终态，幂等返回：payoutNo:{}", payout.getPayoutNo());
            }
            return;
        }

        boolean[] handled = {false};
        transactionTemplate.executeWithoutResult(status -> {
            // CAS 幂等：打款单 打款中→成功
            LocalDateTime finishTime = notifyResult.getPayoutTime() == null ? LocalDateTime.now() : notifyResult.getPayoutTime();
            boolean cas = payoutManager.markSuccessCas(payout.getId(), notifyResult.getChannelPayoutNo(), finishTime);
            if (!cas) {
                return;
            }
            handled[0] = true;
            // 记账：负债清偿 + 资产提出（借主体待结算/贷渠道在途），biz_time 取渠道侧打款完成时间
            ledgerService.recordPayoutSuccess(payout, notifyResult.getChannelPayoutNo(), notifyResult.getPayoutTime());
        });

        if (!handled[0]) {
            log.info("打款回调重复到达，打款单已终态，幂等返回：payoutNo:{}", payout.getPayoutNo());
            return;
        }
        log.info("打款回调处理成功：payoutNo:{}，amountFen:{}，商户号:{}，渠道打款单号:{}",
                payout.getPayoutNo(), payout.getAmountFen(), payout.getPayeeAccountNo(), notifyResult.getChannelPayoutNo());
    }

    // ==================== 管理端查询 ====================

    /**
     * 打款单分页查询（管理端）
     */
    @SuppressWarnings("unchecked")
    public PageResult<PayoutVO> queryPayoutPage(PayoutQueryForm queryForm) {
        Page<PayeePayoutEntity> page = (Page<PayeePayoutEntity>) SmartPageUtil.convert2PageQuery(queryForm);
        PayoutStatusEnum status = PayoutStatusEnum.fromCode(queryForm.getStatus());
        PayoutRunTypeEnum runType = PayoutRunTypeEnum.fromCode(queryForm.getRunType());
        LambdaQueryWrapper<PayeePayoutEntity> wrapper = new LambdaQueryWrapper<PayeePayoutEntity>()
                .eq(SmartStringUtil.isNotEmpty(queryForm.getPayoutNo()), PayeePayoutEntity::getPayoutNo, queryForm.getPayoutNo())
                .eq(SmartStringUtil.isNotEmpty(queryForm.getPayeeAccountNo()), PayeePayoutEntity::getPayeeAccountNo, queryForm.getPayeeAccountNo())
                .eq(status != null, PayeePayoutEntity::getStatus, status)
                .eq(runType != null, PayeePayoutEntity::getRunType, runType)
                .ge(queryForm.getBeginTime() != null, PayeePayoutEntity::getCreateTime, queryForm.getBeginTime())
                .le(queryForm.getEndTime() != null, PayeePayoutEntity::getCreateTime, queryForm.getEndTime())
                .eq(PayeePayoutEntity::getDeletedFlag, false)
                .orderByDesc(PayeePayoutEntity::getId);
        Page<PayeePayoutEntity> result = payoutManager.page(page, wrapper);
        List<PayoutVO> list = result.getRecords().stream().map(this::toPayoutVO).toList();
        return SmartPageUtil.convert2PageResult(result, list);
    }

    /**
     * 各主体可结算余额列表（管理端发起打款弹窗：选主体 + 展示可打款上限）
     */
    public List<PayoutBalanceVO> queryPayeeBalanceList() {
        // 打款中的主体集合（批量标记，避免逐主体查询）
        Set<String> processingPayees = payoutManager.listProcessing().stream()
                .map(PayeePayoutEntity::getPayeeAccountNo)
                .collect(Collectors.toSet());
        // 主体名称快照（payee_account：payeeNo → ownerName）
        Map<String, String> payeeNames = payeeAccountManager.list().stream()
                .filter(p -> p.getPayeeNo() != null && !Boolean.TRUE.equals(p.getDeletedFlag()))
                .collect(Collectors.toMap(PayeeAccountEntity::getPayeeNo, PayeeAccountEntity::getOwnerName, (a, b) -> a));
        List<PayoutBalanceVO> list = new ArrayList<>();
        for (LedgerAccountEntity account : accountManager.listAll()) {
            if (account.getSubjectCode() != LedgerSubjectEnum.PAYEE_PAYABLE) {
                continue;
            }
            long balance = account.getBalanceFen() == null ? 0 : account.getBalanceFen();
            if (balance <= 0) {
                continue;
            }
            PayoutBalanceVO vo = new PayoutBalanceVO();
            vo.setPayeeAccountNo(account.getPayeeAccountNo());
            vo.setPayeeName(payeeNames.get(account.getPayeeAccountNo()));
            vo.setBalanceFen(balance);
            vo.setProcessingFlag(processingPayees.contains(account.getPayeeAccountNo()));
            list.add(vo);
        }
        return list;
    }

    /**
     * 主体「主体待结算」账户余额（= 可结算余额：已支付 - 已退款 - 已打款）
     */
    private long payableBalance(String payeeAccountNo) {
        LedgerAccountEntity account = accountManager.getBySubjectAndPayee(LedgerSubjectEnum.PAYEE_PAYABLE, payeeAccountNo);
        return account == null || account.getBalanceFen() == null ? 0 : account.getBalanceFen();
    }

    private PayeePayoutEntity buildPayout(PayeeAccountEntity payee, int amount, PayoutRunTypeEnum runType) {
        PayeePayoutEntity payout = new PayeePayoutEntity();
        payout.setPayoutNo(PayNoUtil.generate(PayNoUtil.PAYOUT_PREFIX));
        payout.setPayeeAccountNo(payee.getPayeeNo());
        payout.setPayeeName(payee.getOwnerName());
        payout.setAmountFen(amount);
        payout.setStatus(PayoutStatusEnum.PROCESSING);
        // 防重键占位：打款中期间该主体不能再有第二笔在途打款（终态置 NULL 释放）
        payout.setPendingKey(payee.getPayeeNo());
        payout.setRunType(runType);
        payout.setDeletedFlag(false);
        return payout;
    }

    private PayoutVO toPayoutVO(PayeePayoutEntity payout) {
        PayoutVO vo = new PayoutVO();
        vo.setId(payout.getId());
        vo.setPayoutNo(payout.getPayoutNo());
        vo.setPayeeAccountNo(payout.getPayeeAccountNo());
        vo.setPayeeName(payout.getPayeeName());
        vo.setAmountFen(payout.getAmountFen());
        PayoutStatusEnum status = payout.getStatus();
        vo.setStatus(status == null ? null : status.getCode());
        vo.setStatusName(status == null ? null : status.getLabel());
        vo.setChannelPayoutNo(payout.getChannelPayoutNo());
        PayoutRunTypeEnum runType = payout.getRunType();
        vo.setRunType(runType == null ? null : runType.getCode());
        vo.setRunTypeName(runType == null ? null : runType.getLabel());
        vo.setFailReason(payout.getFailReason());
        vo.setFinishTime(payout.getFinishTime());
        vo.setCreateTime(payout.getCreateTime());
        return vo;
    }
}
