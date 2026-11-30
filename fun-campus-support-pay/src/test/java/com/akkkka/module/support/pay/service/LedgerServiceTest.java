package com.akkkka.module.support.pay.service;

import java.time.LocalDateTime;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DuplicateKeyException;

import com.akkkka.common.exception.BusinessException;
import com.akkkka.module.support.pay.constant.LedgerDirectionEnum;
import com.akkkka.module.support.pay.constant.LedgerSubjectEnum;
import com.akkkka.module.support.pay.constant.PayBizTypeEnum;
import com.akkkka.module.support.pay.constant.PayoutStatusEnum;
import com.akkkka.module.support.pay.dao.LedgerAccountDao;
import com.akkkka.module.support.pay.domain.entity.LedgerAccountEntity;
import com.akkkka.module.support.pay.domain.entity.LedgerEntryEntity;
import com.akkkka.module.support.pay.domain.entity.LedgerVoucherEntity;
import com.akkkka.module.support.pay.domain.entity.PayeePayoutEntity;
import com.akkkka.module.support.pay.domain.vo.LedgerAccountSummaryVO;
import com.akkkka.module.support.pay.domain.vo.LedgerAccountVO;
import com.akkkka.module.support.pay.domain.vo.LedgerVoucherDetailVO;
import com.akkkka.module.support.pay.manager.LedgerAccountManager;
import com.akkkka.module.support.pay.manager.LedgerEntryManager;
import com.akkkka.module.support.pay.manager.LedgerVoucherManager;
import com.akkkka.module.support.pay.port.StubOrderView;
import com.akkkka.module.support.pay.port.StubRefundView;
import com.akkkka.module.support.pay.util.PayNoUtil;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.contains;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.startsWith;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * 记账服务 单元测试（复式记账：凭证与分录生成 / 借贷平衡 / 科目过账 / 幂等 / 试算平衡）
 * <p>
 * 覆盖：支付成功记「借渠道在途、贷主体待结算」两条分录且账户余额均增；
 * 退款成功反向冲销「借主体待结算、贷渠道在途」且余额均减；
 * 凭证头携带渠道单号与渠道侧交易时间（对账归账口径）；
 * 幂等两道防线（先查后插跳过 / 唯一索引并发拦截）；
 * 商户号缺失与金额非法属于上游数据异常直接失败暴露；
 * 首次记账按「科目 × 商户号」自动开户；平衡断言与试算平衡校验
 * <p>
 * 账户/凭证/分录均 mock，断言聚焦「服务层产出的记账指令」：
 * 凭证头字段、分录方向金额、过账 SQL 参数；落库正确性由集成测试覆盖
 *
 * @Author akkkka114514
 * @Date 2026-10-16
 */
@ExtendWith(MockitoExtension.class)
public class LedgerServiceTest {

    private static final String PAYEE = "MCH1000001";

    private static final String ORDER_NO = "AO1";

    @Mock
    private LedgerAccountManager accountManager;

    @Mock
    private LedgerVoucherManager voucherManager;

    @Mock
    private LedgerEntryManager entryManager;

    @Mock
    private LedgerAccountDao accountDao;

    @InjectMocks
    private LedgerService ledgerService;

    // ---------------------------------- recordPaySuccess ----------------------------------

    @Test
    void recordPaySuccess_whenValid_recordsDoubleEntryAndAppliesAccounts() {
        stubVoucherSaveAssignId();
        stubAccount(1L, LedgerSubjectEnum.CHANNEL_IN_TRANSIT);
        stubAccount(2L, LedgerSubjectEnum.PAYEE_PAYABLE);
        LocalDateTime payTime = LocalDateTime.of(2026, 10, 15, 10, 30, 0);

        ledgerService.recordPaySuccess(order(150), "MOCKPAYAO1", payTime);

        // 凭证头：支付入账、业务单号=订单号、携带渠道单号与渠道侧交易时间（对账圈日口径）
        ArgumentCaptor<LedgerVoucherEntity> voucherCaptor = ArgumentCaptor.forClass(LedgerVoucherEntity.class);
        verify(voucherManager).save(voucherCaptor.capture());
        LedgerVoucherEntity voucher = voucherCaptor.getValue();
        assertTrue(voucher.getVoucherNo().startsWith(PayNoUtil.VOUCHER_PAY_PREFIX));
        assertEquals(PayBizTypeEnum.PAY, voucher.getBizType());
        assertEquals(ORDER_NO, voucher.getBizNo());
        assertEquals(ORDER_NO, voucher.getOrderNo());
        assertEquals(PAYEE, voucher.getPayeeAccountNo());
        assertEquals(150, voucher.getAmountFen().intValue());
        assertEquals("MOCKPAYAO1", voucher.getChannelOrderNo());
        assertEquals(payTime, voucher.getBizTime());
        assertFalse(voucher.getDeletedFlag());

        // 分录：有借必有贷——借渠道在途（资产借方余额）、贷主体待结算（负债贷方余额）
        ArgumentCaptor<LedgerEntryEntity> entryCaptor = ArgumentCaptor.forClass(LedgerEntryEntity.class);
        verify(entryManager, times(2)).save(entryCaptor.capture());
        List<LedgerEntryEntity> entries = entryCaptor.getAllValues();
        LedgerEntryEntity debitEntry = entries.get(0);
        assertEquals(LedgerSubjectEnum.CHANNEL_IN_TRANSIT, debitEntry.getSubjectCode());
        assertEquals(LedgerDirectionEnum.DEBIT, debitEntry.getDirection());
        assertEquals(150, debitEntry.getAmountFen().intValue());
        assertEquals(1L, debitEntry.getAccountId());
        assertEquals(PAYEE, debitEntry.getPayeeAccountNo());
        LedgerEntryEntity creditEntry = entries.get(1);
        assertEquals(LedgerSubjectEnum.PAYEE_PAYABLE, creditEntry.getSubjectCode());
        assertEquals(LedgerDirectionEnum.CREDIT, creditEntry.getDirection());
        assertEquals(150, creditEntry.getAmountFen().intValue());
        assertEquals(2L, creditEntry.getAccountId());

        // 过账：资产借增 +150、负债贷增 +150（与分录方向同向时余额增加）
        verify(accountDao).applyEntry(1L, 150, 0, 150);
        verify(accountDao).applyEntry(2L, 0, 150, 150);
    }

    @Test
    void recordPaySuccess_whenTradeTimeMissing_fallsBackToNow() {
        stubVoucherSaveAssignId();
        stubAccount(1L, LedgerSubjectEnum.CHANNEL_IN_TRANSIT);
        stubAccount(2L, LedgerSubjectEnum.PAYEE_PAYABLE);
        LocalDateTime before = LocalDateTime.now();

        ledgerService.recordPaySuccess(order(150), "MOCKPAYAO1", null);

        ArgumentCaptor<LedgerVoucherEntity> voucherCaptor = ArgumentCaptor.forClass(LedgerVoucherEntity.class);
        verify(voucherManager).save(voucherCaptor.capture());
        // 渠道未携带交易时间时兜底入账时间，保证 biz_time 非空可圈日
        assertNotNull(voucherCaptor.getValue().getBizTime());
        assertFalse(voucherCaptor.getValue().getBizTime().isBefore(before.minusSeconds(1)));
    }

    @Test
    void recordPaySuccess_whenVoucherExists_skipsIdempotently() {
        // 幂等第一道：同一业务单号已记过账（重复回调/重投）
        when(voucherManager.getByBiz(PayBizTypeEnum.PAY, ORDER_NO)).thenReturn(new LedgerVoucherEntity());

        ledgerService.recordPaySuccess(order(150), "MOCKPAYAO1", LocalDateTime.now());

        verify(voucherManager, never()).save(any());
        verifyNoInteractions(accountManager, entryManager, accountDao);
    }

    @Test
    void recordPaySuccess_whenConcurrentDuplicate_skipsIdempotently() {
        // 幂等第二道：并发重复记账被唯一索引拦截，视为已记账不抛异常
        when(voucherManager.save(any(LedgerVoucherEntity.class)))
                .thenThrow(new DuplicateKeyException("uk_biz"));

        assertDoesNotThrow(() -> ledgerService.recordPaySuccess(order(150), "MOCKPAYAO1", LocalDateTime.now()));

        verifyNoInteractions(accountManager, entryManager, accountDao);
    }

    @Test
    void recordPaySuccess_whenPayeeMissing_failsFast() {
        StubOrderView order = order(150);
        order.setPayeeAccountNo(null);

        IllegalStateException ex = assertThrows(IllegalStateException.class,
                () -> ledgerService.recordPaySuccess(order, "MOCKPAYAO1", LocalDateTime.now()));
        assertTrue(ex.getMessage().contains("缺少收款商户号"));
        verifyNoInteractions(voucherManager, accountManager, entryManager, accountDao);
    }

    @Test
    void recordPaySuccess_whenAmountNotPositive_failsFast() {
        IllegalStateException ex = assertThrows(IllegalStateException.class,
                () -> ledgerService.recordPaySuccess(order(0), "MOCKPAYAO1", LocalDateTime.now()));
        assertTrue(ex.getMessage().contains("金额非法"));
        verifyNoInteractions(voucherManager, accountManager, entryManager, accountDao);
    }

    @Test
    void recordPaySuccess_whenAccountNotExist_opensAccountThenApplies() {
        stubVoucherSaveAssignId();
        // 首次记账：两个科目均无账户 → 自动开户（id 由落库回填）
        when(accountManager.getBySubjectAndPayee(any(LedgerSubjectEnum.class), eq(PAYEE))).thenReturn(null);
        when(accountManager.save(any(LedgerAccountEntity.class))).thenAnswer(invocation -> {
            LedgerAccountEntity account = invocation.getArgument(0);
            account.setId(account.getSubjectCode() == LedgerSubjectEnum.CHANNEL_IN_TRANSIT ? 11L : 12L);
            return true;
        });

        ledgerService.recordPaySuccess(order(150), "MOCKPAYAO1", LocalDateTime.now());

        ArgumentCaptor<LedgerAccountEntity> accountCaptor = ArgumentCaptor.forClass(LedgerAccountEntity.class);
        verify(accountManager, times(2)).save(accountCaptor.capture());
        List<LedgerAccountEntity> accounts = accountCaptor.getAllValues();
        assertEquals(LedgerSubjectEnum.CHANNEL_IN_TRANSIT, accounts.get(0).getSubjectCode());
        assertEquals(0L, accounts.get(0).getBalanceFen().longValue());
        assertEquals(LedgerSubjectEnum.PAYEE_PAYABLE, accounts.get(1).getSubjectCode());
        verify(accountDao).applyEntry(11L, 150, 0, 150);
        verify(accountDao).applyEntry(12L, 0, 150, 150);
    }

    // ---------------------------------- recordRefundSuccess ----------------------------------

    @Test
    void recordRefundSuccess_whenValid_reversesDoubleEntryAndBalance() {
        stubVoucherSaveAssignId();
        stubAccount(1L, LedgerSubjectEnum.CHANNEL_IN_TRANSIT);
        stubAccount(2L, LedgerSubjectEnum.PAYEE_PAYABLE);
        StubRefundView refund = refund("RF1");
        LocalDateTime refundTime = LocalDateTime.of(2026, 10, 15, 12, 0, 0);

        ledgerService.recordRefundSuccess(order(150), refund, "MOCKRFRF1", refundTime);

        // 凭证头：退款出账、业务单号=退款单号、金额取原订单快照
        ArgumentCaptor<LedgerVoucherEntity> voucherCaptor = ArgumentCaptor.forClass(LedgerVoucherEntity.class);
        verify(voucherManager).save(voucherCaptor.capture());
        LedgerVoucherEntity voucher = voucherCaptor.getValue();
        assertTrue(voucher.getVoucherNo().startsWith(PayNoUtil.VOUCHER_REFUND_PREFIX));
        assertEquals(PayBizTypeEnum.REFUND, voucher.getBizType());
        assertEquals("RF1", voucher.getBizNo());
        assertEquals(ORDER_NO, voucher.getOrderNo());
        assertEquals(PAYEE, voucher.getPayeeAccountNo());
        assertEquals("MOCKRFRF1", voucher.getChannelOrderNo());
        assertEquals(refundTime, voucher.getBizTime());

        // 反向冲销：借主体待结算、贷渠道在途——两条分录方向均与支付相反
        ArgumentCaptor<LedgerEntryEntity> entryCaptor = ArgumentCaptor.forClass(LedgerEntryEntity.class);
        verify(entryManager, times(2)).save(entryCaptor.capture());
        List<LedgerEntryEntity> entries = entryCaptor.getAllValues();
        assertEquals(LedgerSubjectEnum.PAYEE_PAYABLE, entries.get(0).getSubjectCode());
        assertEquals(LedgerDirectionEnum.DEBIT, entries.get(0).getDirection());
        assertEquals(LedgerSubjectEnum.CHANNEL_IN_TRANSIT, entries.get(1).getSubjectCode());
        assertEquals(LedgerDirectionEnum.CREDIT, entries.get(1).getDirection());

        // 过账：两条分录均与科目余额方向反向 → 余额均减 150
        verify(accountDao).applyEntry(2L, 150, 0, -150);
        verify(accountDao).applyEntry(1L, 0, 150, -150);
    }

    // ---------------------------------- recordPayoutSuccess ----------------------------------

    @Test
    void recordPayoutSuccess_whenValid_recordsDoubleEntryAndDecreasesBalances() {
        stubVoucherSaveAssignId();
        stubAccount(1L, LedgerSubjectEnum.CHANNEL_IN_TRANSIT);
        stubAccount(2L, LedgerSubjectEnum.PAYEE_PAYABLE);
        PayeePayoutEntity payout = payout("PO123", 250);
        LocalDateTime payoutTime = LocalDateTime.of(2026, 10, 16, 4, 0, 0);

        ledgerService.recordPayoutSuccess(payout, "MOCKPOPO123", payoutTime);

        // 凭证头：打款出账、业务单号=打款单号、携带渠道侧打款完成时间（与渠道账单 trade_time 同源）
        ArgumentCaptor<LedgerVoucherEntity> voucherCaptor = ArgumentCaptor.forClass(LedgerVoucherEntity.class);
        verify(voucherManager).save(voucherCaptor.capture());
        LedgerVoucherEntity voucher = voucherCaptor.getValue();
        assertTrue(voucher.getVoucherNo().startsWith(PayNoUtil.VOUCHER_PAYOUT_PREFIX));
        assertEquals(PayBizTypeEnum.PAYOUT, voucher.getBizType());
        assertEquals("PO123", voucher.getBizNo());
        assertEquals("PO123", voucher.getOrderNo());
        assertEquals(PAYEE, voucher.getPayeeAccountNo());
        assertEquals(250, voucher.getAmountFen().intValue());
        assertEquals("MOCKPOPO123", voucher.getChannelOrderNo());
        assertEquals(payoutTime, voucher.getBizTime());
        assertFalse(voucher.getDeletedFlag());

        // 分录：与支付入账反向——借主体待结算（负债清偿）、贷渠道在途（资产提出）
        ArgumentCaptor<LedgerEntryEntity> entryCaptor = ArgumentCaptor.forClass(LedgerEntryEntity.class);
        verify(entryManager, times(2)).save(entryCaptor.capture());
        List<LedgerEntryEntity> entries = entryCaptor.getAllValues();
        LedgerEntryEntity debitEntry = entries.get(0);
        assertEquals(LedgerSubjectEnum.PAYEE_PAYABLE, debitEntry.getSubjectCode());
        assertEquals(LedgerDirectionEnum.DEBIT, debitEntry.getDirection());
        assertEquals(250, debitEntry.getAmountFen().intValue());
        assertEquals(2L, debitEntry.getAccountId());
        LedgerEntryEntity creditEntry = entries.get(1);
        assertEquals(LedgerSubjectEnum.CHANNEL_IN_TRANSIT, creditEntry.getSubjectCode());
        assertEquals(LedgerDirectionEnum.CREDIT, creditEntry.getDirection());
        assertEquals(250, creditEntry.getAmountFen().intValue());
        assertEquals(1L, creditEntry.getAccountId());

        // 过账：负债借减、资产贷减 → 余额均减 250（对支付入账的完全冲销，资金闭环）
        verify(accountDao).applyEntry(2L, 250, 0, -250);
        verify(accountDao).applyEntry(1L, 0, 250, -250);
    }

    @Test
    void recordPayoutSuccess_whenTradeTimeMissing_fallsBackToNow() {
        stubVoucherSaveAssignId();
        stubAccount(1L, LedgerSubjectEnum.CHANNEL_IN_TRANSIT);
        stubAccount(2L, LedgerSubjectEnum.PAYEE_PAYABLE);
        LocalDateTime before = LocalDateTime.now();

        ledgerService.recordPayoutSuccess(payout("PO124", 100), "MOCKPOPO124", null);

        ArgumentCaptor<LedgerVoucherEntity> voucherCaptor = ArgumentCaptor.forClass(LedgerVoucherEntity.class);
        verify(voucherManager).save(voucherCaptor.capture());
        // 渠道未携带打款完成时间时兜底入账时间，保证 biz_time 非空可圈日
        assertNotNull(voucherCaptor.getValue().getBizTime());
        assertFalse(voucherCaptor.getValue().getBizTime().isBefore(before.minusSeconds(1)));
    }

    // ---------------------------------- assertBalanced（防呆断言） ----------------------------------

    @Test
    void assertBalanced_whenDebitEqualsCredit_passes() {
        assertDoesNotThrow(() -> LedgerService.assertBalanced(List.of(
                new LedgerService.LedgerPlanEntry(LedgerSubjectEnum.CHANNEL_IN_TRANSIT, LedgerDirectionEnum.DEBIT, 150),
                new LedgerService.LedgerPlanEntry(LedgerSubjectEnum.PAYEE_PAYABLE, LedgerDirectionEnum.CREDIT, 150))));
    }

    @Test
    void assertBalanced_whenDebitCreditNotEqual_throws() {
        IllegalStateException ex = assertThrows(IllegalStateException.class, () -> LedgerService.assertBalanced(List.of(
                new LedgerService.LedgerPlanEntry(LedgerSubjectEnum.CHANNEL_IN_TRANSIT, LedgerDirectionEnum.DEBIT, 150),
                new LedgerService.LedgerPlanEntry(LedgerSubjectEnum.PAYEE_PAYABLE, LedgerDirectionEnum.CREDIT, 100))));
        assertTrue(ex.getMessage().contains("借贷不平衡"));
    }

    @Test
    void assertBalanced_whenOnlyOneEntry_throws() {
        IllegalStateException ex = assertThrows(IllegalStateException.class, () -> LedgerService.assertBalanced(List.of(
                new LedgerService.LedgerPlanEntry(LedgerSubjectEnum.CHANNEL_IN_TRANSIT, LedgerDirectionEnum.DEBIT, 150))));
        assertTrue(ex.getMessage().contains("至少需要两条分录"));
    }

    @Test
    void assertBalanced_whenBothSidesZero_throws() {
        IllegalStateException ex = assertThrows(IllegalStateException.class, () -> LedgerService.assertBalanced(List.of(
                new LedgerService.LedgerPlanEntry(LedgerSubjectEnum.CHANNEL_IN_TRANSIT, LedgerDirectionEnum.DEBIT, 0),
                new LedgerService.LedgerPlanEntry(LedgerSubjectEnum.PAYEE_PAYABLE, LedgerDirectionEnum.CREDIT, 0))));
        assertTrue(ex.getMessage().contains("借贷不平衡"));
    }

    // ---------------------------------- 管理端查询 ----------------------------------

    @Test
    void queryAccountSummary_whenBalanced_calculatesTrialBalance() {
        when(accountManager.listAll()).thenReturn(List.of(
                account(1L, LedgerSubjectEnum.CHANNEL_IN_TRANSIT, 300L),
                account(2L, LedgerSubjectEnum.PAYEE_PAYABLE, 200L),
                account(3L, LedgerSubjectEnum.PAYEE_PAYABLE, 100L)));

        LedgerAccountSummaryVO summary = ledgerService.queryAccountSummary();

        // 每笔凭证借贷相等 ⇒ 资产余额合计 == 负债余额合计
        assertEquals(3, summary.getAccounts().size());
        assertEquals(300L, summary.getAssetTotalFen().longValue());
        assertEquals(300L, summary.getLiabilityTotalFen().longValue());
        assertTrue(summary.getBalanced());
        LedgerAccountVO first = summary.getAccounts().get(0);
        assertEquals("CHANNEL_IN_TRANSIT", first.getSubjectCode());
        assertEquals("渠道在途资金", first.getSubjectName());
        assertEquals(LedgerDirectionEnum.DEBIT.getCode(), first.getBalanceDirection().intValue());
    }

    @Test
    void queryAccountSummary_whenImbalanced_reportsUnbalanced() {
        when(accountManager.listAll()).thenReturn(List.of(
                account(1L, LedgerSubjectEnum.CHANNEL_IN_TRANSIT, 300L),
                account(2L, LedgerSubjectEnum.PAYEE_PAYABLE, 200L)));

        LedgerAccountSummaryVO summary = ledgerService.queryAccountSummary();

        // 资产合计 != 负债合计 → 试算不平衡（账务被破坏的信号）
        assertEquals(300L, summary.getAssetTotalFen().longValue());
        assertEquals(200L, summary.getLiabilityTotalFen().longValue());
        assertFalse(summary.getBalanced());
    }

    @Test
    void voucherDetail_whenVoucherExists_returnsEntriesOrderedByDirection() {
        LedgerVoucherEntity voucher = new LedgerVoucherEntity();
        voucher.setId(5L);
        voucher.setVoucherNo("VCHP1");
        voucher.setBizType(PayBizTypeEnum.PAY);
        voucher.setBizNo(ORDER_NO);
        voucher.setAmountFen(150);
        voucher.setDeletedFlag(false);
        when(voucherManager.getById(5L)).thenReturn(voucher);
        when(entryManager.listByVoucherId(5L)).thenReturn(List.of(
                entry(LedgerSubjectEnum.CHANNEL_IN_TRANSIT, LedgerDirectionEnum.DEBIT, 150),
                entry(LedgerSubjectEnum.PAYEE_PAYABLE, LedgerDirectionEnum.CREDIT, 150)));

        LedgerVoucherDetailVO detail = ledgerService.voucherDetail(5L);

        assertEquals("支付入账", detail.getVoucher().getBizTypeName());
        assertEquals(2, detail.getEntries().size());
        assertEquals("借", detail.getEntries().get(0).getDirectionName());
        assertEquals("渠道在途资金", detail.getEntries().get(0).getSubjectName());
        assertEquals("贷", detail.getEntries().get(1).getDirectionName());
    }

    @Test
    void voucherDetail_whenVoucherNotExist_throwsBusinessException() {
        when(voucherManager.getById(9L)).thenReturn(null);

        BusinessException ex = assertThrows(BusinessException.class, () -> ledgerService.voucherDetail(9L));
        assertTrue(ex.getMessage().contains("凭证不存在"));
        verifyNoInteractions(entryManager);
    }

    // ---------------------------------- 数据构造 ----------------------------------

    private StubOrderView order(int amountFen) {
        StubOrderView order = new StubOrderView();
        order.setId(1L);
        order.setOrderNo(ORDER_NO);
        order.setActivityId(7L);
        order.setUserId(20L);
        order.setAmountFen(amountFen);
        order.setPayeeAccountNo(PAYEE);
        return order;
    }

    private StubRefundView refund(String refundNo) {
        StubRefundView refund = new StubRefundView();
        refund.setId(9L);
        refund.setRefundNo(refundNo);
        refund.setOrderId(1L);
        return refund;
    }

    private PayeePayoutEntity payout(String payoutNo, int amountFen) {
        PayeePayoutEntity payout = new PayeePayoutEntity();
        payout.setId(3L);
        payout.setPayoutNo(payoutNo);
        payout.setPayeeAccountNo(PAYEE);
        payout.setAmountFen(amountFen);
        payout.setStatus(PayoutStatusEnum.PROCESSING);
        return payout;
    }

    private LedgerAccountEntity account(Long id, LedgerSubjectEnum subject, long balanceFen) {
        LedgerAccountEntity account = new LedgerAccountEntity();
        account.setId(id);
        account.setSubjectCode(subject);
        account.setPayeeAccountNo(PAYEE);
        account.setDebitTotalFen(0L);
        account.setCreditTotalFen(0L);
        account.setBalanceFen(balanceFen);
        return account;
    }

    private LedgerEntryEntity entry(LedgerSubjectEnum subject, LedgerDirectionEnum direction, int amountFen) {
        LedgerEntryEntity entry = new LedgerEntryEntity();
        entry.setSubjectCode(subject);
        entry.setDirection(direction);
        entry.setAmountFen(amountFen);
        entry.setPayeeAccountNo(PAYEE);
        return entry;
    }

    /**
     * 模拟凭证落库回填自增主键（分录挂靠凭证 id）
     */
    private void stubVoucherSaveAssignId() {
        when(voucherManager.save(any(LedgerVoucherEntity.class))).thenAnswer(invocation -> {
            invocation.getArgument(0, LedgerVoucherEntity.class).setId(100L);
            return true;
        });
    }

    private void stubAccount(Long id, LedgerSubjectEnum subject) {
        when(accountManager.getBySubjectAndPayee(subject, PAYEE)).thenReturn(account(id, subject, 0L));
    }
}
