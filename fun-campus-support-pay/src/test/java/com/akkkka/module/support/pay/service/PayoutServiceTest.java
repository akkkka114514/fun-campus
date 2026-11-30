package com.akkkka.module.support.pay.service;

import java.time.LocalDateTime;
import java.util.List;
import java.util.function.Consumer;

import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.support.TransactionTemplate;

import com.akkkka.common.exception.BusinessException;
import com.akkkka.module.support.pay.constant.LedgerSubjectEnum;
import com.akkkka.module.support.pay.constant.PayoutRunTypeEnum;
import com.akkkka.module.support.pay.constant.PayoutStatusEnum;
import com.akkkka.module.support.pay.domain.dto.PayoutChannelResult;
import com.akkkka.module.support.pay.domain.dto.PayoutNotifyResult;
import com.akkkka.module.support.pay.domain.entity.LedgerAccountEntity;
import com.akkkka.module.support.pay.domain.entity.PayeeAccountEntity;
import com.akkkka.module.support.pay.domain.entity.PayeePayoutEntity;
import com.akkkka.module.support.pay.domain.vo.PayoutBalanceVO;
import com.akkkka.module.support.pay.domain.vo.PayoutVO;
import com.akkkka.module.support.pay.manager.LedgerAccountManager;
import com.akkkka.module.support.pay.manager.PayeeAccountManager;
import com.akkkka.module.support.pay.manager.PayeePayoutManager;
import com.akkkka.module.support.pay.util.PayNoUtil;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.startsWith;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * 打款服务 单元测试（结算出款：发起校验 / 防超打 / 防重 / 渠道受理 / 回调幂等 / 回调记账 / 可结算列表）
 * <p>
 * 覆盖三层防线：金额上限（不超过「主体待结算」余额）、在途互斥（有打款中单据拒绝，
 * 并发由 uk_pending_key 唯一索引兜底）、账随资金动（受理不记账，成功回调 CAS 通过才记账）；
 * 受理失败（渠道异常/被拒）标记失败释放防重键且不记账；
 * 回调成功在事务内 CAS+记账（幂等），失败回调只释放防重键不动账
 * <p>
 * manager/渠道/记账均 mock，断言聚焦「服务层产出的打款指令与状态流转」；
 * 落库与真实渠道交互正确性由 mock 渠道测试与集成测试覆盖
 *
 * @Author akkkka114514
 * @Date 2026-10-16
 */
@ExtendWith(MockitoExtension.class)
public class PayoutServiceTest {

    private static final String PAYEE = "MCH1000001";

    @Mock
    private PayeePayoutManager payoutManager;

    @Mock
    private PayeeAccountManager payeeAccountManager;

    @Mock
    private LedgerAccountManager accountManager;

    @Mock
    private LedgerService ledgerService;

    @Mock
    private PaymentService paymentService;

    @Mock
    private TransactionTemplate transactionTemplate;

    @InjectMocks
    private PayoutService payoutService;

    @BeforeEach
    void initTableInfo() {
        // 服务内部构建 LambdaUpdateWrapper 回写渠道打款单号：单元测试无 MyBatis 容器，
        // 需手动初始化实体 TableInfo 供 lambda 列解析（生产环境由 Mapper 注册时自动完成）
        if (TableInfoHelper.getTableInfo(PayeePayoutEntity.class) == null) {
            TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), ""), PayeePayoutEntity.class);
        }
    }

    // ---------------------------------- runPayout ----------------------------------

    @Test
    void runPayout_whenAmountAbsent_paysFullBalanceAndUpdatesChannelNo() {
        when(payeeAccountManager.getByPayeeNo(PAYEE)).thenReturn(payee(PAYEE, "主体A"));
        stubPayableBalance(500L);
        stubPayoutSaveAssignId(66L);
        when(paymentService.payout(any(PayeePayoutEntity.class))).thenReturn(accepted("MOCKPOPO123"));

        PayoutVO vo = payoutService.runPayout(PAYEE, null, PayoutRunTypeEnum.SCHEDULED);

        // 建单：PO 前缀、全额（500）、打款中、占防重键（商户号）、触发方式留痕
        ArgumentCaptor<PayeePayoutEntity> captor = ArgumentCaptor.forClass(PayeePayoutEntity.class);
        verify(payoutManager).save(captor.capture());
        PayeePayoutEntity saved = captor.getValue();
        assertTrue(saved.getPayoutNo().startsWith(PayNoUtil.PAYOUT_PREFIX));
        assertEquals(PAYEE, saved.getPayeeAccountNo());
        assertEquals("主体A", saved.getPayeeName());
        assertEquals(500, saved.getAmountFen().intValue());
        assertEquals(PayoutStatusEnum.PROCESSING, saved.getStatus());
        assertEquals(PAYEE, saved.getPendingKey());
        assertEquals(PayoutRunTypeEnum.SCHEDULED, saved.getRunType());
        assertFalse(saved.getDeletedFlag());

        // 受理成功：回写渠道打款单号，返回「打款中」视图，无失败标记
        verify(payoutManager).update(any());
        assertEquals("MOCKPOPO123", vo.getChannelPayoutNo());
        assertEquals(1, vo.getStatus().intValue());
        assertEquals(500, vo.getAmountFen().intValue());
        verify(payoutManager, never()).markFailedCas(any(), anyString());
    }

    @Test
    void runPayout_whenAmountProvided_usesProvidedAmount() {
        when(payeeAccountManager.getByPayeeNo(PAYEE)).thenReturn(payee(PAYEE, "主体A"));
        stubPayableBalance(500L);
        stubPayoutSaveAssignId(66L);
        when(paymentService.payout(any(PayeePayoutEntity.class))).thenReturn(accepted("MOCKPOPO123"));

        PayoutVO vo = payoutService.runPayout(PAYEE, 200, PayoutRunTypeEnum.MANUAL);

        ArgumentCaptor<PayeePayoutEntity> captor = ArgumentCaptor.forClass(PayeePayoutEntity.class);
        verify(payoutManager).save(captor.capture());
        assertEquals(200, captor.getValue().getAmountFen().intValue());
        assertEquals(PayoutRunTypeEnum.MANUAL, captor.getValue().getRunType());
        assertEquals(200, vo.getAmountFen().intValue());
    }

    @Test
    void runPayout_whenPayeeNotExist_rejects() {
        when(payeeAccountManager.getByPayeeNo(PAYEE)).thenReturn(null);

        BusinessException ex = assertThrows(BusinessException.class,
                () -> payoutService.runPayout(PAYEE, null, PayoutRunTypeEnum.MANUAL));

        assertTrue(ex.getMessage().contains("收款主体不存在"));
        verifyNoInteractions(payoutManager, paymentService);
    }

    @Test
    void runPayout_whenNoPayableBalance_rejects() {
        when(payeeAccountManager.getByPayeeNo(PAYEE)).thenReturn(payee(PAYEE, "主体A"));
        stubPayableBalance(0L);

        BusinessException ex = assertThrows(BusinessException.class,
                () -> payoutService.runPayout(PAYEE, null, PayoutRunTypeEnum.SCHEDULED));

        assertTrue(ex.getMessage().contains("无可结算余额"));
        verify(payoutManager, never()).save(any());
        verifyNoInteractions(paymentService);
    }

    @Test
    void runPayout_whenAmountExceedsBalance_rejects() {
        when(payeeAccountManager.getByPayeeNo(PAYEE)).thenReturn(payee(PAYEE, "主体A"));
        stubPayableBalance(100L);

        BusinessException ex = assertThrows(BusinessException.class,
                () -> payoutService.runPayout(PAYEE, 200, PayoutRunTypeEnum.MANUAL));

        assertTrue(ex.getMessage().contains("超过可结算余额"));
        verify(payoutManager, never()).save(any());
        verifyNoInteractions(paymentService);
    }

    @Test
    void runPayout_whenProcessingExists_rejects() {
        when(payeeAccountManager.getByPayeeNo(PAYEE)).thenReturn(payee(PAYEE, "主体A"));
        stubPayableBalance(500L);
        when(payoutManager.getProcessingByPayee(PAYEE)).thenReturn(processingPayout(9L, PAYEE));

        BusinessException ex = assertThrows(BusinessException.class,
                () -> payoutService.runPayout(PAYEE, null, PayoutRunTypeEnum.MANUAL));

        assertTrue(ex.getMessage().contains("打款中单据"));
        verify(payoutManager, never()).save(any());
        verifyNoInteractions(paymentService);
    }

    @Test
    void runPayout_whenConcurrentDuplicate_rejectsAndSkipsChannel() {
        when(payeeAccountManager.getByPayeeNo(PAYEE)).thenReturn(payee(PAYEE, "主体A"));
        stubPayableBalance(500L);
        // 并发发起被 uk_pending_key 唯一索引拦截
        when(payoutManager.save(any(PayeePayoutEntity.class))).thenThrow(new DuplicateKeyException("uk_pending_key"));

        BusinessException ex = assertThrows(BusinessException.class,
                () -> payoutService.runPayout(PAYEE, null, PayoutRunTypeEnum.MANUAL));

        assertTrue(ex.getMessage().contains("打款中单据"));
        verify(paymentService, never()).payout(any());
    }

    @Test
    void runPayout_whenChannelCallThrows_marksFailedAndReleasesPendingKey() {
        when(payeeAccountManager.getByPayeeNo(PAYEE)).thenReturn(payee(PAYEE, "主体A"));
        stubPayableBalance(500L);
        stubPayoutSaveAssignId(66L);
        when(paymentService.payout(any(PayeePayoutEntity.class))).thenThrow(new IllegalStateException("read timeout"));

        BusinessException ex = assertThrows(BusinessException.class,
                () -> payoutService.runPayout(PAYEE, null, PayoutRunTypeEnum.SCHEDULED));

        assertTrue(ex.getMessage().contains("渠道打款受理失败"));
        // 受理阶段失败即释放防重键（允许重发），且不记账
        verify(payoutManager).markFailedCas(eq(66L), contains("渠道调用异常"));
        verifyNoInteractions(ledgerService);
    }

    @Test
    void runPayout_whenChannelRejects_marksFailedWithReason() {
        when(payeeAccountManager.getByPayeeNo(PAYEE)).thenReturn(payee(PAYEE, "主体A"));
        stubPayableBalance(500L);
        stubPayoutSaveAssignId(66L);
        PayoutChannelResult rejected = new PayoutChannelResult();
        rejected.setAccepted(false);
        rejected.setFailReason("渠道拒绝受理：商户请求验签失败");
        when(paymentService.payout(any(PayeePayoutEntity.class))).thenReturn(rejected);

        BusinessException ex = assertThrows(BusinessException.class,
                () -> payoutService.runPayout(PAYEE, null, PayoutRunTypeEnum.MANUAL));

        assertTrue(ex.getMessage().contains("渠道打款受理失败"));
        verify(payoutManager).markFailedCas(eq(66L), contains("商户请求验签失败"));
        verifyNoInteractions(ledgerService);
    }

    // ---------------------------------- handlePayoutNotify ----------------------------------

    @Test
    void handlePayoutNotify_whenSuccess_casThenRecordsLedgerInTransaction() {
        PayeePayoutEntity payout = processingPayout(66L, PAYEE);
        when(payoutManager.getByPayoutNo("PO1")).thenReturn(payout);
        when(payoutManager.markSuccessCas(eq(66L), eq("MOCKPOPO1"), any())).thenReturn(true);
        stubTransactionTemplate();
        PayoutNotifyResult notify = notify("PO1", true, LocalDateTime.of(2026, 10, 16, 4, 0, 0));

        payoutService.handlePayoutNotify(notify);

        // CAS（打款中→成功）+ 记账（借主体待结算/贷渠道在途）在同一事务；biz_time 取渠道打款完成时间
        verify(payoutManager).markSuccessCas(eq(66L), eq("MOCKPOPO1"), eq(notify.getPayoutTime()));
        verify(ledgerService).recordPayoutSuccess(payout, "MOCKPOPO1", notify.getPayoutTime());
    }

    @Test
    void handlePayoutNotify_whenCasFails_idempotentAndSkipsLedger() {
        PayeePayoutEntity payout = processingPayout(66L, PAYEE);
        when(payoutManager.getByPayoutNo("PO1")).thenReturn(payout);
        // 重复/乱序回调：打款单已终态，CAS 失败 → 幂等返回，不重复记账
        when(payoutManager.markSuccessCas(eq(66L), any(), any())).thenReturn(false);
        stubTransactionTemplate();

        payoutService.handlePayoutNotify(notify("PO1", true, LocalDateTime.now()));

        verify(ledgerService, never()).recordPayoutSuccess(any(), any(), any());
    }

    @Test
    void handlePayoutNotify_whenFailedCallback_marksFailedAndSkipsLedger() {
        PayeePayoutEntity payout = processingPayout(66L, PAYEE);
        when(payoutManager.getByPayoutNo("PO1")).thenReturn(payout);
        when(payoutManager.markFailedCas(eq(66L), anyString())).thenReturn(true);
        PayoutNotifyResult notify = notify("PO1", false, null);

        payoutService.handlePayoutNotify(notify);

        // 渠道打款失败：释放防重键（允许重发），钱仍在渠道侧 → 不记账
        verify(payoutManager).markFailedCas(eq(66L), contains("渠道打款失败"));
        verifyNoInteractions(transactionTemplate);
        verifyNoInteractions(ledgerService);
    }

    @Test
    void handlePayoutNotify_whenPayoutNotFound_ignored() {
        when(payoutManager.getByPayoutNo("PO404")).thenReturn(null);

        payoutService.handlePayoutNotify(notify("PO404", true, LocalDateTime.now()));

        verifyNoInteractions(ledgerService, transactionTemplate);
    }

    @Test
    void handlePayoutNotify_whenPayoutNoMissing_ignored() {
        payoutService.handlePayoutNotify(new PayoutNotifyResult());

        verifyNoInteractions(payoutManager, ledgerService, transactionTemplate);
    }

    // ---------------------------------- queryPayeeBalanceList ----------------------------------

    @Test
    void queryPayeeBalanceList_returnsPositiveBalancesWithNameAndProcessingFlag() {
        when(payoutManager.listProcessing()).thenReturn(List.of(processingPayout(9L, PAYEE)));
        when(payeeAccountManager.list()).thenReturn(List.of(payee(PAYEE, "主体A"), payee("MCH2", "主体B")));
        when(accountManager.listAll()).thenReturn(List.of(
                account(LedgerSubjectEnum.PAYEE_PAYABLE, PAYEE, 500L),
                account(LedgerSubjectEnum.PAYEE_PAYABLE, "MCH2", 0L),
                account(LedgerSubjectEnum.CHANNEL_IN_TRANSIT, PAYEE, 500L)));

        List<PayoutBalanceVO> list = payoutService.queryPayeeBalanceList();

        // 仅返回「主体待结算」正余额主体；打款中主体标记 processingFlag 由前端禁选
        assertEquals(1, list.size());
        PayoutBalanceVO vo = list.get(0);
        assertEquals(PAYEE, vo.getPayeeAccountNo());
        assertEquals("主体A", vo.getPayeeName());
        assertEquals(500L, vo.getBalanceFen().longValue());
        assertTrue(vo.getProcessingFlag());
    }

    // ---------------------------------- 数据构造 ----------------------------------

    private PayeeAccountEntity payee(String payeeNo, String ownerName) {
        PayeeAccountEntity entity = new PayeeAccountEntity();
        entity.setPayeeNo(payeeNo);
        entity.setOwnerName(ownerName);
        entity.setDeletedFlag(false);
        return entity;
    }

    private LedgerAccountEntity account(LedgerSubjectEnum subject, String payeeNo, long balanceFen) {
        LedgerAccountEntity account = new LedgerAccountEntity();
        account.setSubjectCode(subject);
        account.setPayeeAccountNo(payeeNo);
        account.setBalanceFen(balanceFen);
        return account;
    }

    private PayeePayoutEntity processingPayout(Long id, String payeeNo) {
        PayeePayoutEntity payout = new PayeePayoutEntity();
        payout.setId(id);
        payout.setPayoutNo("PO_EXIST");
        payout.setPayeeAccountNo(payeeNo);
        payout.setAmountFen(100);
        payout.setStatus(PayoutStatusEnum.PROCESSING);
        payout.setPendingKey(payeeNo);
        return payout;
    }

    private PayoutChannelResult accepted(String channelPayoutNo) {
        PayoutChannelResult result = new PayoutChannelResult();
        result.setAccepted(true);
        result.setChannelPayoutNo(channelPayoutNo);
        return result;
    }

    private PayoutNotifyResult notify(String payoutNo, boolean success, LocalDateTime payoutTime) {
        PayoutNotifyResult notify = new PayoutNotifyResult();
        notify.setPayoutNo(payoutNo);
        notify.setSuccess(success);
        if (success) {
            notify.setChannelPayoutNo("MOCKPOPO1");
            notify.setPayoutTime(payoutTime);
        } else {
            notify.setFailReason("渠道打款失败");
        }
        return notify;
    }

    private void stubPayableBalance(long balanceFen) {
        when(accountManager.getBySubjectAndPayee(LedgerSubjectEnum.PAYEE_PAYABLE, PAYEE))
                .thenReturn(account(LedgerSubjectEnum.PAYEE_PAYABLE, PAYEE, balanceFen));
    }

    private void stubPayoutSaveAssignId(Long id) {
        when(payoutManager.save(any(PayeePayoutEntity.class))).thenAnswer(invocation -> {
            invocation.getArgument(0, PayeePayoutEntity.class).setId(id);
            return true;
        });
    }

    /**
     * 模拟 TransactionTemplate：立即执行事务回调（无真实事务，验证事务内逻辑编排）
     */
    private void stubTransactionTemplate() {
        doAnswer(invocation -> {
            Consumer<TransactionStatus> action = invocation.getArgument(0);
            action.accept(null);
            return null;
        }).when(transactionTemplate).executeWithoutResult(any());
    }
}
