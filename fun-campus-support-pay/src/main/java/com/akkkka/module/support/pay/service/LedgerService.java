package com.akkkka.module.support.pay.service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.akkkka.common.code.UserErrorCode;
import com.akkkka.common.domain.PageResult;
import com.akkkka.common.exception.BusinessException;
import com.akkkka.common.util.SmartPageUtil;
import com.akkkka.common.util.SmartStringUtil;
import com.akkkka.module.support.pay.constant.LedgerDirectionEnum;
import com.akkkka.module.support.pay.constant.LedgerSubjectEnum;
import com.akkkka.module.support.pay.constant.PayBizTypeEnum;
import com.akkkka.module.support.pay.dao.LedgerAccountDao;
import com.akkkka.module.support.pay.domain.entity.LedgerAccountEntity;
import com.akkkka.module.support.pay.domain.entity.LedgerEntryEntity;
import com.akkkka.module.support.pay.domain.entity.LedgerVoucherEntity;
import com.akkkka.module.support.pay.domain.entity.PayeePayoutEntity;
import com.akkkka.module.support.pay.domain.form.LedgerVoucherQueryForm;
import com.akkkka.module.support.pay.domain.vo.LedgerAccountSummaryVO;
import com.akkkka.module.support.pay.domain.vo.LedgerAccountVO;
import com.akkkka.module.support.pay.domain.vo.LedgerEntryVO;
import com.akkkka.module.support.pay.domain.vo.LedgerVoucherDetailVO;
import com.akkkka.module.support.pay.domain.vo.LedgerVoucherVO;
import com.akkkka.module.support.pay.manager.LedgerAccountManager;
import com.akkkka.module.support.pay.manager.LedgerEntryManager;
import com.akkkka.module.support.pay.manager.LedgerVoucherManager;
import com.akkkka.module.support.pay.port.PayOrderView;
import com.akkkka.module.support.pay.port.PayRefundView;
import com.akkkka.module.support.pay.util.PayNoUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;

import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * 记账服务（复式记账：有借必有贷、借贷必相等）
 * <p>
 * 记账时点与资金事实严格对齐：支付成功回调 CAS 入账后记「借渠道在途、贷主体待结算」，
 * 退款成功回调 CAS 入账后反向冲销「借主体待结算、贷渠道在途」，
 * 打款成功回调 CAS 入账后记「借主体待结算、贷渠道在途」（负债清偿 + 资产提出）
 * ——账随资金动，不随单据动
 * <p>
 * 三重防线保证账务正确：
 * 1. 幂等：同一业务单号（bizType + bizNo）只记一次账，先查后插 + 唯一索引兜底并发；
 * 2. 平衡：每条凭证在落库前做借贷平衡断言（至少一借一贷、借方合计 == 贷方合计）；
 * 3. 原子过账：分录过账走 SQL 自增表达式累计发生额与余额，杜绝读改写竞态
 * <p>
 * 账户：按「科目 × 收款商户号」自动开户（并发开户靠唯一索引兜底）；
 * 余额方向：资产类（渠道在途）借方余额、负债类（主体待结算）贷方余额。
 * 全部凭证借贷平衡 ⇒ 资产余额合计 == 负债余额合计，账户列表以此做试算平衡
 * <p>
 * 事务：记账与业务状态变更（订单/退款单 CAS）在同一事务，业务回滚记账一并回滚；
 * 记账失败抛出异常会让回调应答失败，渠道按策略重投——宁可重投，不能入账不记账
 *
 * @Author akkkka114514
 * @Date 2026-10-16
 * @Copyright akkkka114514
 */
@Slf4j
@Service
@AllArgsConstructor
public class LedgerService {

    private final LedgerAccountManager accountManager;

    private final LedgerVoucherManager voucherManager;

    private final LedgerEntryManager entryManager;

    private final LedgerAccountDao accountDao;

    // ==================== 记账（支付/退款回调事务内调用） ====================

    /**
     * 记支付成功账：借「渠道在途资金」、贷「主体待结算」
     *
     * @param order          支付订单视图
     * @param channelOrderNo 渠道支付单号
     * @param tradeTime      渠道侧支付时间（对账归账口径；为空时兜底当前时间）
     */
    @Transactional(rollbackFor = Exception.class)
    public void recordPaySuccess(PayOrderView order, String channelOrderNo, LocalDateTime tradeTime) {
        recordVoucher(PayBizTypeEnum.PAY, order.getOrderNo(), order.getOrderNo(), order.getPayeeAccountNo(),
                order.getAmountFen(), channelOrderNo, tradeTime,
                "支付成功入账（渠道单号：" + Objects.toString(channelOrderNo, "") + "）");
    }

    /**
     * 记退款成功账：借「主体待结算」、贷「渠道在途资金」（原路退回，反向冲销）
     *
     * @param order           订单视图（退款金额与收款商户号均取订单快照）
     * @param refund          退款单视图
     * @param channelRefundNo 渠道退款单号
     * @param tradeTime       渠道侧退款时间（为空时兜底当前时间）
     */
    @Transactional(rollbackFor = Exception.class)
    public void recordRefundSuccess(PayOrderView order, PayRefundView refund, String channelRefundNo, LocalDateTime tradeTime) {
        recordVoucher(PayBizTypeEnum.REFUND, refund.getRefundNo(), order.getOrderNo(), order.getPayeeAccountNo(),
                order.getAmountFen(), channelRefundNo, tradeTime,
                "退款成功出账（渠道退款单号：" + Objects.toString(channelRefundNo, "") + "）");
    }

    /**
     * 记打款成功账：借「主体待结算」、贷「渠道在途资金」（负债清偿 + 资产提出）
     * <p>
     * 资金闭环的最后一环：不做打款，「主体待结算」永远无法清偿、主体实际拿不到钱；
     * 商户号与金额取打款单快照（发起时已校验不超过可结算余额，此处为硬前提直接采用）
     *
     * @param payout          打款单（同模块实体，商户号/金额发起时快照）
     * @param channelPayoutNo 渠道打款单号
     * @param tradeTime       渠道侧打款完成时间（对账归账口径；为空时兜底当前时间）
     */
    @Transactional(rollbackFor = Exception.class)
    public void recordPayoutSuccess(PayeePayoutEntity payout, String channelPayoutNo, LocalDateTime tradeTime) {
        recordVoucher(PayBizTypeEnum.PAYOUT, payout.getPayoutNo(), payout.getPayoutNo(), payout.getPayeeAccountNo(),
                payout.getAmountFen(), channelPayoutNo, tradeTime,
                "打款成功出账（渠道打款单号：" + Objects.toString(channelPayoutNo, "") + "）");
    }

    /**
     * 记账核心：组装凭证 + 借贷两条分录 → 平衡校验 → 落库过账
     */
    private void recordVoucher(PayBizTypeEnum bizType, String bizNo, String orderNo, String payeeAccountNo,
                               Integer amountFen, String channelOrderNo, LocalDateTime bizTime, String remark) {
        // 账户维度与金额是记账的硬前提，缺失属于上游数据异常，直接失败暴露
        if (SmartStringUtil.isEmpty(payeeAccountNo)) {
            throw new IllegalStateException("记账失败：缺少收款商户号，bizNo:" + bizNo);
        }
        if (amountFen == null || amountFen <= 0) {
            throw new IllegalStateException("记账失败：金额非法，bizNo:" + bizNo + "，amountFen:" + amountFen);
        }
        // 幂等第一道：同一业务单号已记过账直接跳过（重复回调/重投场景）
        if (voucherManager.getByBiz(bizType, bizNo) != null) {
            log.info("记账幂等跳过（凭证已存在）：bizType:{}，bizNo:{}", bizType.getLabel(), bizNo);
            return;
        }

        boolean payInbound = bizType == PayBizTypeEnum.PAY;
        // 支付成功：借渠道在途、贷主体待结算（钱进渠道，平台欠主体）；
        // 退款成功：借主体待结算、贷渠道在途（反向冲销）；打款成功同向（负债清偿 + 资产提出）
        List<LedgerPlanEntry> plan = payInbound
                ? List.of(new LedgerPlanEntry(LedgerSubjectEnum.CHANNEL_IN_TRANSIT, LedgerDirectionEnum.DEBIT, amountFen),
                          new LedgerPlanEntry(LedgerSubjectEnum.PAYEE_PAYABLE, LedgerDirectionEnum.CREDIT, amountFen))
                : List.of(new LedgerPlanEntry(LedgerSubjectEnum.PAYEE_PAYABLE, LedgerDirectionEnum.DEBIT, amountFen),
                          new LedgerPlanEntry(LedgerSubjectEnum.CHANNEL_IN_TRANSIT, LedgerDirectionEnum.CREDIT, amountFen));
        assertBalanced(plan);

        LedgerVoucherEntity voucher = new LedgerVoucherEntity();
        voucher.setVoucherNo(PayNoUtil.generate(voucherPrefix(bizType)));
        voucher.setBizType(bizType);
        voucher.setBizNo(bizNo);
        voucher.setOrderNo(orderNo);
        voucher.setPayeeAccountNo(payeeAccountNo);
        voucher.setAmountFen(amountFen);
        voucher.setChannelOrderNo(channelOrderNo);
        voucher.setBizTime(bizTime == null ? LocalDateTime.now() : bizTime);
        voucher.setRemark(remark);
        voucher.setDeletedFlag(false);
        try {
            voucherManager.save(voucher);
        } catch (DuplicateKeyException e) {
            // 幂等第二道：并发重复记账被唯一索引拦住，视为已记账
            log.info("记账幂等跳过（并发重复，唯一索引拦截）：bizType:{}，bizNo:{}", bizType.getLabel(), bizNo);
            return;
        }

        for (LedgerPlanEntry planEntry : plan) {
            LedgerAccountEntity account = ensureAccount(planEntry.subject(), payeeAccountNo);
            LedgerEntryEntity entry = new LedgerEntryEntity();
            entry.setVoucherId(voucher.getId());
            entry.setVoucherNo(voucher.getVoucherNo());
            entry.setAccountId(account.getId());
            entry.setSubjectCode(planEntry.subject());
            entry.setPayeeAccountNo(payeeAccountNo);
            entry.setDirection(planEntry.direction());
            entry.setAmountFen(planEntry.amountFen());
            entry.setDeletedFlag(false);
            entryManager.save(entry);
            // 账户过账：发生额累计 + 余额按方向增减（SQL 自增表达式，并发安全）
            long balanceDelta = planEntry.direction() == planEntry.subject().getBalanceDirection()
                    ? planEntry.amountFen() : -planEntry.amountFen();
            accountDao.applyEntry(account.getId(),
                    planEntry.direction() == LedgerDirectionEnum.DEBIT ? planEntry.amountFen() : 0,
                    planEntry.direction() == LedgerDirectionEnum.CREDIT ? planEntry.amountFen() : 0,
                    balanceDelta);
        }
        log.info("记账完成：voucherNo:{}，bizType:{}，bizNo:{}，amountFen:{}，商户号:{}",
                voucher.getVoucherNo(), bizType.getLabel(), bizNo, amountFen, payeeAccountNo);
    }

    /**
     * 凭证号前缀按业务类型区分（VCHP 支付入账 / VCHR 退款出账 / VCHS 打款出账）
     */
    private static String voucherPrefix(PayBizTypeEnum bizType) {
        return switch (bizType) {
            case PAY -> PayNoUtil.VOUCHER_PAY_PREFIX;
            case REFUND -> PayNoUtil.VOUCHER_REFUND_PREFIX;
            case PAYOUT -> PayNoUtil.VOUCHER_PAYOUT_PREFIX;
        };
    }

    /**
     * 借贷平衡校验：至少一借一贷、借贷金额合计相等且大于零
     * <p>
     * 分录集由代码生成，此处是防呆断言：未来扩展分录（手续费、分账）时，
     * 任何不平衡的分录都必须在落库前暴露
     */
    static void assertBalanced(List<LedgerPlanEntry> entries) {
        if (entries == null || entries.size() < 2) {
            throw new IllegalStateException("记账失败：凭证至少需要两条分录（有借必有贷）");
        }
        long debitTotal = entries.stream()
                .filter(e -> e.direction() == LedgerDirectionEnum.DEBIT)
                .mapToLong(LedgerPlanEntry::amountFen).sum();
        long creditTotal = entries.stream()
                .filter(e -> e.direction() == LedgerDirectionEnum.CREDIT)
                .mapToLong(LedgerPlanEntry::amountFen).sum();
        if (debitTotal <= 0 || debitTotal != creditTotal) {
            throw new IllegalStateException("记账失败：凭证借贷不平衡（借 " + debitTotal + " 分 / 贷 " + creditTotal + " 分）");
        }
    }

    /**
     * 获取或创建账户（幂等开户）
     */
    private LedgerAccountEntity ensureAccount(LedgerSubjectEnum subjectCode, String payeeAccountNo) {
        LedgerAccountEntity account = accountManager.getBySubjectAndPayee(subjectCode, payeeAccountNo);
        if (account != null) {
            return account;
        }
        LedgerAccountEntity created = new LedgerAccountEntity();
        created.setSubjectCode(subjectCode);
        created.setPayeeAccountNo(payeeAccountNo);
        created.setDebitTotalFen(0L);
        created.setCreditTotalFen(0L);
        created.setBalanceFen(0L);
        created.setDeletedFlag(false);
        try {
            accountManager.save(created);
            return created;
        } catch (DuplicateKeyException e) {
            // 并发开户：唯一索引兜底，重查已建账户
            return accountManager.getBySubjectAndPayee(subjectCode, payeeAccountNo);
        }
    }

    /**
     * 凭证分录计划（组装期数据：落库前的平衡校验与过账都基于它）
     */
    record LedgerPlanEntry(LedgerSubjectEnum subject, LedgerDirectionEnum direction, int amountFen) {
    }

    // ==================== 管理端查询 ====================

    /**
     * 账户列表 + 试算平衡（管理端账务查询页顶部）
     */
    public LedgerAccountSummaryVO queryAccountSummary() {
        List<LedgerAccountEntity> accounts = accountManager.listAll();
        List<LedgerAccountVO> voList = new ArrayList<>(accounts.size());
        long assetTotal = 0;
        long liabilityTotal = 0;
        for (LedgerAccountEntity account : accounts) {
            voList.add(toAccountVO(account));
            long balance = account.getBalanceFen() == null ? 0 : account.getBalanceFen();
            if (account.getSubjectCode() == LedgerSubjectEnum.CHANNEL_IN_TRANSIT) {
                assetTotal += balance;
            } else {
                liabilityTotal += balance;
            }
        }
        LedgerAccountSummaryVO summary = new LedgerAccountSummaryVO();
        summary.setAccounts(voList);
        summary.setAssetTotalFen(assetTotal);
        summary.setLiabilityTotalFen(liabilityTotal);
        summary.setBalanced(assetTotal == liabilityTotal);
        return summary;
    }

    /**
     * 凭证分页查询（管理端）
     */
    @SuppressWarnings("unchecked")
    public PageResult<LedgerVoucherVO> queryVoucherPage(LedgerVoucherQueryForm queryForm) {
        Page<LedgerVoucherEntity> page = (Page<LedgerVoucherEntity>) SmartPageUtil.convert2PageQuery(queryForm);
        PayBizTypeEnum bizType = PayBizTypeEnum.fromCode(queryForm.getBizType());
        LambdaQueryWrapper<LedgerVoucherEntity> wrapper = new LambdaQueryWrapper<LedgerVoucherEntity>()
                .eq(bizType != null, LedgerVoucherEntity::getBizType, bizType)
                .eq(SmartStringUtil.isNotEmpty(queryForm.getBizNo()), LedgerVoucherEntity::getBizNo, queryForm.getBizNo())
                .eq(SmartStringUtil.isNotEmpty(queryForm.getOrderNo()), LedgerVoucherEntity::getOrderNo, queryForm.getOrderNo())
                .eq(SmartStringUtil.isNotEmpty(queryForm.getPayeeAccountNo()), LedgerVoucherEntity::getPayeeAccountNo, queryForm.getPayeeAccountNo())
                .ge(queryForm.getBeginBizTime() != null, LedgerVoucherEntity::getBizTime, queryForm.getBeginBizTime())
                .le(queryForm.getEndBizTime() != null, LedgerVoucherEntity::getBizTime, queryForm.getEndBizTime())
                .eq(LedgerVoucherEntity::getDeletedFlag, false)
                .orderByDesc(LedgerVoucherEntity::getBizTime)
                .orderByDesc(LedgerVoucherEntity::getId);
        Page<LedgerVoucherEntity> result = voucherManager.page(page, wrapper);
        List<LedgerVoucherVO> list = result.getRecords().stream().map(this::toVoucherVO).toList();
        return SmartPageUtil.convert2PageResult(result, list);
    }

    /**
     * 凭证详情（凭证头 + 借贷分录，管理端点开凭证查看）
     */
    public LedgerVoucherDetailVO voucherDetail(Long voucherId) {
        LedgerVoucherEntity voucher = voucherManager.getById(voucherId);
        if (voucher == null || Boolean.TRUE.equals(voucher.getDeletedFlag())) {
            throw new BusinessException(UserErrorCode.PARAM_ERROR, "凭证不存在");
        }
        List<LedgerEntryVO> entries = entryManager.listByVoucherId(voucherId).stream()
                .map(this::toEntryVO)
                .toList();
        LedgerVoucherDetailVO detail = new LedgerVoucherDetailVO();
        detail.setVoucher(toVoucherVO(voucher));
        detail.setEntries(entries);
        return detail;
    }

    private LedgerAccountVO toAccountVO(LedgerAccountEntity account) {
        LedgerAccountVO vo = new LedgerAccountVO();
        vo.setId(account.getId());
        LedgerSubjectEnum subject = account.getSubjectCode();
        vo.setSubjectCode(subject == null ? null : subject.getCode());
        vo.setSubjectName(subject == null ? null : subject.getLabel());
        LedgerDirectionEnum balanceDirection = subject == null ? null : subject.getBalanceDirection();
        vo.setBalanceDirection(balanceDirection == null ? null : balanceDirection.getCode());
        vo.setBalanceDirectionName(balanceDirection == null ? null : balanceDirection.getLabel());
        vo.setPayeeAccountNo(account.getPayeeAccountNo());
        vo.setDebitTotalFen(account.getDebitTotalFen());
        vo.setCreditTotalFen(account.getCreditTotalFen());
        vo.setBalanceFen(account.getBalanceFen());
        return vo;
    }

    private LedgerVoucherVO toVoucherVO(LedgerVoucherEntity voucher) {
        LedgerVoucherVO vo = new LedgerVoucherVO();
        vo.setId(voucher.getId());
        vo.setVoucherNo(voucher.getVoucherNo());
        PayBizTypeEnum bizType = voucher.getBizType();
        vo.setBizType(bizType == null ? null : bizType.getCode());
        vo.setBizTypeName(bizType == null ? null : bizType.getLabel());
        vo.setBizNo(voucher.getBizNo());
        vo.setOrderNo(voucher.getOrderNo());
        vo.setPayeeAccountNo(voucher.getPayeeAccountNo());
        vo.setAmountFen(voucher.getAmountFen());
        vo.setChannelOrderNo(voucher.getChannelOrderNo());
        vo.setBizTime(voucher.getBizTime());
        vo.setRemark(voucher.getRemark());
        return vo;
    }

    private LedgerEntryVO toEntryVO(LedgerEntryEntity entry) {
        LedgerEntryVO vo = new LedgerEntryVO();
        vo.setId(entry.getId());
        LedgerDirectionEnum direction = entry.getDirection();
        vo.setDirection(direction == null ? null : direction.getCode());
        vo.setDirectionName(direction == null ? null : direction.getLabel());
        LedgerSubjectEnum subject = entry.getSubjectCode();
        vo.setSubjectCode(subject == null ? null : subject.getCode());
        vo.setSubjectName(subject == null ? null : subject.getLabel());
        vo.setPayeeAccountNo(entry.getPayeeAccountNo());
        vo.setAmountFen(entry.getAmountFen());
        return vo;
    }
}
