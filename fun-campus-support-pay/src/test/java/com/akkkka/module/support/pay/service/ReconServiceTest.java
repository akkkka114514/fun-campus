package com.akkkka.module.support.pay.service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.akkkka.common.exception.BusinessException;
import com.akkkka.module.support.pay.channel.PaymentChannel;
import com.akkkka.module.support.pay.constant.PayBizTypeEnum;
import com.akkkka.module.support.pay.constant.PayChannelEnum;
import com.akkkka.module.support.pay.constant.ReconBatchStatusEnum;
import com.akkkka.module.support.pay.constant.ReconDiffHandleStatusEnum;
import com.akkkka.module.support.pay.constant.ReconDiffTypeEnum;
import com.akkkka.module.support.pay.constant.ReconRunTypeEnum;
import com.akkkka.module.support.pay.domain.dto.ChannelBillDTO;
import com.akkkka.module.support.pay.domain.entity.LedgerVoucherEntity;
import com.akkkka.module.support.pay.domain.entity.ReconBatchEntity;
import com.akkkka.module.support.pay.domain.entity.ReconDiffEntity;
import com.akkkka.module.support.pay.domain.form.ReconDiffHandleForm;
import com.akkkka.module.support.pay.domain.form.ReconDiffQueryForm;
import com.akkkka.module.support.pay.domain.vo.ReconRunResultVO;
import com.akkkka.module.support.pay.manager.LedgerVoucherManager;
import com.akkkka.module.support.pay.manager.ReconBatchManager;
import com.akkkka.module.support.pay.manager.ReconDiffManager;
import com.akkkka.module.support.pay.util.PayNoUtil;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.contains;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.startsWith;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * 对账服务 单元测试（渠道账单 vs 平台凭证：逐笔比对 / 四类差异 / 批次汇总 / 差异处理闭环）
 * <p>
 * 覆盖：全对平不落差异；渠道有平台无、平台有渠道无、金额不一致、收款商户号不一致四类差异；
 * 金额与商户号同时不一致时只记金额差异一条；批次汇总（平台/渠道笔数金额、状态、触发方式）；
 * 渠道账单下载失败直接抛出、不落批次不产生假差异；手动对账拒绝未来日期；
 * 差异处理 CAS 防重复 + 全部处理完毕批次闭环流转「差异已处理」；差异查询批次id必填
 * <p>
 * 渠道账单以 mock 的 PaymentChannel#downloadBill 注入，断言聚焦：
 * 平台账窗口取值、匹配与差异生成、批次落库字段、差异处理流转
 *
 * @Author akkkka114514
 * @Date 2026-10-16
 */
@ExtendWith(MockitoExtension.class)
public class ReconServiceTest {

    private static final LocalDate BILL_DATE = LocalDate.of(2026, 10, 15);

    private static final String PAYEE = "MCH1000001";

    @Mock
    private PaymentService paymentService;

    @Mock
    private LedgerVoucherManager voucherManager;

    @Mock
    private ReconBatchManager batchManager;

    @Mock
    private ReconDiffManager diffManager;

    @Mock
    private PaymentChannel channel;

    @InjectMocks
    private ReconService reconService;

    @BeforeEach
    void initTableInfo() {
        // 服务内部构建 LambdaUpdateWrapper 做批次 CAS 流转：单元测试无 MyBatis 容器，
        // 需手动初始化实体 TableInfo 供 lambda 列解析（生产环境由 Mapper 注册时自动完成）
        initTableInfoIfAbsent(ReconBatchEntity.class);
        initTableInfoIfAbsent(ReconDiffEntity.class);
    }

    private static void initTableInfoIfAbsent(Class<?> entityClass) {
        if (TableInfoHelper.getTableInfo(entityClass) == null) {
            TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), ""), entityClass);
        }
    }

    // ---------------------------------- 对账执行 ----------------------------------

    @Test
    void runReconcile_whenAllMatched_balancedBatchWithoutDiff() {
        givenChannel();
        when(channel.downloadBill(BILL_DATE)).thenReturn(List.of(
                channelBill(PayBizTypeEnum.PAY, "AO1", PAYEE, 150),
                channelBill(PayBizTypeEnum.REFUND, "RF1", PAYEE, 150)));
        when(voucherManager.listByBizTimeWindow(BILL_DATE.atStartOfDay(), BILL_DATE.plusDays(1).atStartOfDay()))
                .thenReturn(List.of(
                        voucher(PayBizTypeEnum.PAY, "AO1", PAYEE, 150),
                        voucher(PayBizTypeEnum.REFUND, "RF1", PAYEE, 150)));
        stubBatchSaveAssignId(1L);

        ReconRunResultVO result = reconService.runReconcile(BILL_DATE, ReconRunTypeEnum.MANUAL);

        // 平台账按渠道交易时间圈日：[billDate 00:00, 次日 00:00)
        verify(voucherManager).listByBizTimeWindow(
                LocalDateTime.of(2026, 10, 15, 0, 0), LocalDateTime.of(2026, 10, 16, 0, 0));
        // 两侧逐笔对上：无差异、批次对平
        ArgumentCaptor<ReconBatchEntity> batchCaptor = ArgumentCaptor.forClass(ReconBatchEntity.class);
        verify(batchManager).save(batchCaptor.capture());
        ReconBatchEntity batch = batchCaptor.getValue();
        assertTrue(batch.getBatchNo().startsWith(PayNoUtil.RECON_BATCH_PREFIX));
        assertEquals(PayChannelEnum.MOCK.getChannelCode(), batch.getChannel());
        assertEquals(BILL_DATE, batch.getBillDate());
        assertEquals(2, batch.getPlatformCount().intValue());
        assertEquals(300L, batch.getPlatformAmountFen().longValue());
        assertEquals(2, batch.getChannelCount().intValue());
        assertEquals(300L, batch.getChannelAmountFen().longValue());
        assertEquals(0, batch.getDiffCount().intValue());
        assertEquals(ReconBatchStatusEnum.BALANCED, batch.getStatus());
        assertEquals(ReconRunTypeEnum.MANUAL, batch.getRunType());
        assertFalse(batch.getDeletedFlag());
        // 无差异不落差异明细
        verify(diffManager, never()).saveBatch(any());

        assertEquals(1L, result.getBatchId());
        assertEquals(ReconBatchStatusEnum.BALANCED.getCode(), result.getStatus().intValue());
        assertEquals("对平", result.getStatusName());
        assertEquals(0, result.getDiffCount().intValue());
    }

    @Test
    void runReconcile_whenChannelOnly_reportsChannelOnlyDiff() {
        givenChannel();
        when(channel.downloadBill(BILL_DATE))
                .thenReturn(List.of(channelBill(PayBizTypeEnum.PAY, "AO9", PAYEE, 150)));
        when(voucherManager.listByBizTimeWindow(any(), any())).thenReturn(List.of());
        stubBatchSaveAssignId(2L);

        ReconRunResultVO result = reconService.runReconcile(BILL_DATE, ReconRunTypeEnum.SCHEDULED);

        // 渠道收了钱平台没记账（回调丢失的缺口）
        ReconDiffEntity diff = singleSavedDiff();
        assertEquals(ReconDiffTypeEnum.CHANNEL_ONLY, diff.getDiffType());
        assertEquals(PayBizTypeEnum.PAY, diff.getBizType());
        assertEquals("AO9", diff.getBizNo());
        assertEquals(150, diff.getChannelAmountFen().intValue());
        assertNull(diff.getPlatformAmountFen());
        assertEquals(PAYEE, diff.getChannelPayeeNo());
        assertNull(diff.getPlatformPayeeNo());
        assertEquals("CHAO9", diff.getChannelBillNo());
        assertEquals(2L, diff.getBatchId());
        assertEquals(ReconDiffHandleStatusEnum.PENDING, diff.getHandleStatus());
        assertFalse(diff.getDeletedFlag());
        // 批次：有差异、单边账计入渠道侧合计
        assertEquals(ReconBatchStatusEnum.HAS_DIFF.getCode(), result.getStatus().intValue());
        assertEquals(0, result.getPlatformCount().intValue());
        assertEquals(1, result.getChannelCount().intValue());
        assertEquals(1, result.getDiffCount().intValue());
    }

    @Test
    void runReconcile_whenPlatformOnly_reportsPlatformOnlyDiff() {
        givenChannel();
        when(channel.downloadBill(BILL_DATE)).thenReturn(List.of());
        when(voucherManager.listByBizTimeWindow(any(), any()))
                .thenReturn(List.of(voucher(PayBizTypeEnum.PAY, "AO1", PAYEE, 150)));
        stubBatchSaveAssignId(3L);

        ReconRunResultVO result = reconService.runReconcile(BILL_DATE, ReconRunTypeEnum.SCHEDULED);

        // 平台记了账渠道没有流水（虚假入账，必须排查）
        ReconDiffEntity diff = singleSavedDiff();
        assertEquals(ReconDiffTypeEnum.PLATFORM_ONLY, diff.getDiffType());
        assertEquals("AO1", diff.getBizNo());
        assertEquals(150, diff.getPlatformAmountFen().intValue());
        assertNull(diff.getChannelAmountFen());
        assertEquals(PAYEE, diff.getPlatformPayeeNo());
        assertNull(diff.getChannelPayeeNo());
        assertNull(diff.getChannelBillNo());
        assertEquals(ReconBatchStatusEnum.HAS_DIFF.getCode(), result.getStatus().intValue());
        assertEquals(1, result.getDiffCount().intValue());
    }

    @Test
    void runReconcile_whenPayoutMatched_balancedWithoutDiff() {
        givenChannel();
        // 支付/退款/打款三类流水混合：打款凭 bizType=3 匹配键自动纳入核对
        when(channel.downloadBill(BILL_DATE)).thenReturn(List.of(
                channelBill(PayBizTypeEnum.PAY, "AO1", PAYEE, 150),
                channelBill(PayBizTypeEnum.REFUND, "RF1", PAYEE, 150),
                channelBill(PayBizTypeEnum.PAYOUT, "PO1", PAYEE, 150)));
        when(voucherManager.listByBizTimeWindow(any(), any())).thenReturn(List.of(
                voucher(PayBizTypeEnum.PAY, "AO1", PAYEE, 150),
                voucher(PayBizTypeEnum.REFUND, "RF1", PAYEE, 150),
                voucher(PayBizTypeEnum.PAYOUT, "PO1", PAYEE, 150)));
        stubBatchSaveAssignId(7L);

        ReconRunResultVO result = reconService.runReconcile(BILL_DATE, ReconRunTypeEnum.SCHEDULED);

        // 打款流水双侧对上：无差异、三类业务均计入批次合计
        assertEquals(0, result.getDiffCount().intValue());
        assertEquals(3, result.getPlatformCount().intValue());
        assertEquals(3, result.getChannelCount().intValue());
        verify(diffManager, never()).saveBatch(any());
    }

    @Test
    void runReconcile_whenChannelOnlyPayout_reportsPayoutDiff() {
        givenChannel();
        // 渠道已打款平台未记账（打款回调丢失/掉单）：差异带 bizType=打款，供人工处置
        when(channel.downloadBill(BILL_DATE))
                .thenReturn(List.of(channelBill(PayBizTypeEnum.PAYOUT, "PO9", PAYEE, 150)));
        when(voucherManager.listByBizTimeWindow(any(), any())).thenReturn(List.of());
        stubBatchSaveAssignId(8L);

        reconService.runReconcile(BILL_DATE, ReconRunTypeEnum.SCHEDULED);

        ReconDiffEntity diff = singleSavedDiff();
        assertEquals(ReconDiffTypeEnum.CHANNEL_ONLY, diff.getDiffType());
        assertEquals(PayBizTypeEnum.PAYOUT, diff.getBizType());
        assertEquals("PO9", diff.getBizNo());
        assertEquals(150, diff.getChannelAmountFen().intValue());
        assertNull(diff.getPlatformAmountFen());
    }

    @Test
    void runReconcile_whenAmountMismatch_reportsAmountDiff() {
        givenChannel();
        when(channel.downloadBill(BILL_DATE))
                .thenReturn(List.of(channelBill(PayBizTypeEnum.PAY, "AO1", PAYEE, 200)));
        when(voucherManager.listByBizTimeWindow(any(), any()))
                .thenReturn(List.of(voucher(PayBizTypeEnum.PAY, "AO1", PAYEE, 150)));
        stubBatchSaveAssignId(4L);

        reconService.runReconcile(BILL_DATE, ReconRunTypeEnum.SCHEDULED);

        // 同一笔业务两侧金额不同（资损风险最高）：两侧金额都落差异记录便于对照
        ReconDiffEntity diff = singleSavedDiff();
        assertEquals(ReconDiffTypeEnum.AMOUNT_MISMATCH, diff.getDiffType());
        assertEquals(200, diff.getChannelAmountFen().intValue());
        assertEquals(150, diff.getPlatformAmountFen().intValue());
        assertEquals(PAYEE, diff.getChannelPayeeNo());
        assertEquals(PAYEE, diff.getPlatformPayeeNo());
    }

    @Test
    void runReconcile_whenPayeeMismatch_reportsPayeeDiff() {
        givenChannel();
        when(channel.downloadBill(BILL_DATE))
                .thenReturn(List.of(channelBill(PayBizTypeEnum.PAY, "AO1", "MCH2000001", 150)));
        when(voucherManager.listByBizTimeWindow(any(), any()))
                .thenReturn(List.of(voucher(PayBizTypeEnum.PAY, "AO1", PAYEE, 150)));
        stubBatchSaveAssignId(5L);

        reconService.runReconcile(BILL_DATE, ReconRunTypeEnum.SCHEDULED);

        // 金额一致但收款商户号不一致（串户）：两侧商户号都落差异记录
        ReconDiffEntity diff = singleSavedDiff();
        assertEquals(ReconDiffTypeEnum.PAYEE_MISMATCH, diff.getDiffType());
        assertEquals("MCH2000001", diff.getChannelPayeeNo());
        assertEquals(PAYEE, diff.getPlatformPayeeNo());
    }

    @Test
    void runReconcile_whenAmountAndPayeeBothMismatch_reportsAmountDiffOnly() {
        givenChannel();
        when(channel.downloadBill(BILL_DATE))
                .thenReturn(List.of(channelBill(PayBizTypeEnum.PAY, "AO1", "MCH2000001", 200)));
        when(voucherManager.listByBizTimeWindow(any(), any()))
                .thenReturn(List.of(voucher(PayBizTypeEnum.PAY, "AO1", PAYEE, 150)));
        stubBatchSaveAssignId(6L);

        ReconRunResultVO result = reconService.runReconcile(BILL_DATE, ReconRunTypeEnum.SCHEDULED);

        // 金额与商户号都不一致只记「金额不一致」一条：金额差异是第一处理优先级
        assertEquals(1, result.getDiffCount().intValue());
        ReconDiffEntity diff = singleSavedDiff();
        assertEquals(ReconDiffTypeEnum.AMOUNT_MISMATCH, diff.getDiffType());
    }

    @Test
    void runReconcile_whenDownloadBillFails_throwsWithoutPersisting() {
        when(paymentService.currentChannel()).thenReturn(channel);
        when(channel.downloadBill(BILL_DATE)).thenThrow(new IllegalStateException("渠道账单服务不可用"));

        IllegalStateException ex = assertThrows(IllegalStateException.class,
                () -> reconService.runReconcile(BILL_DATE, ReconRunTypeEnum.SCHEDULED));
        assertTrue(ex.getMessage().contains("渠道账单服务不可用"));

        // 绝不把「渠道无账单」当成「渠道无交易」：不落批次、不产生全量单边假差异
        verifyNoInteractions(voucherManager, batchManager, diffManager);
    }

    @Test
    void runManual_whenFutureDate_throwsBusinessException() {
        LocalDate tomorrow = LocalDate.now().plusDays(1);

        BusinessException ex = assertThrows(BusinessException.class, () -> reconService.runManual(tomorrow));
        assertTrue(ex.getMessage().contains("对账日期不能晚于今天"));
        verifyNoInteractions(paymentService, voucherManager, batchManager, diffManager);
    }

    // ---------------------------------- 差异处理闭环 ----------------------------------

    @Test
    void handleDiff_whenLastPending_transitionsBatchToDiffHandled() {
        when(diffManager.getById(5L)).thenReturn(diff(5L, 9L, "AO1"));
        when(diffManager.handleCas(5L, ReconDiffHandleStatusEnum.HANDLED, "已补账", 66L)).thenReturn(true);
        when(diffManager.countPendingByBatchId(9L)).thenReturn(0L);

        reconService.handleDiff(handleForm(5L, ReconDiffHandleStatusEnum.HANDLED.getCode(), "已补账"), 66L);

        // 最后一笔待处理差异处理完毕 → 批次「有差异」→「差异已处理」闭环（CAS 防并发重复流转）
        verify(batchManager).update(any());
    }

    @Test
    void handleDiff_whenPendingRemains_batchNotUpdated() {
        when(diffManager.getById(5L)).thenReturn(diff(5L, 9L, "AO1"));
        when(diffManager.handleCas(5L, ReconDiffHandleStatusEnum.IGNORED, "误报", 66L)).thenReturn(true);
        when(diffManager.countPendingByBatchId(9L)).thenReturn(2L);

        reconService.handleDiff(handleForm(5L, ReconDiffHandleStatusEnum.IGNORED.getCode(), "误报"), 66L);

        verify(batchManager, never()).update(any());
    }

    @Test
    void handleDiff_whenCasFails_throwsRepeatedHandling() {
        when(diffManager.getById(5L)).thenReturn(diff(5L, 9L, "AO1"));
        when(diffManager.handleCas(5L, ReconDiffHandleStatusEnum.HANDLED, "已补账", 66L)).thenReturn(false);

        BusinessException ex = assertThrows(BusinessException.class, () -> reconService.handleDiff(
                handleForm(5L, ReconDiffHandleStatusEnum.HANDLED.getCode(), "已补账"), 66L));
        assertTrue(ex.getMessage().contains("差异已处理，请勿重复操作"));
        verify(batchManager, never()).update(any());
        verify(diffManager, never()).countPendingByBatchId(anyLong());
    }

    @Test
    void handleDiff_whenTargetStatusPending_throwsParamError() {
        BusinessException ex = assertThrows(BusinessException.class, () -> reconService.handleDiff(
                handleForm(5L, ReconDiffHandleStatusEnum.PENDING.getCode(), "x"), 66L));
        assertTrue(ex.getMessage().contains("处理动作仅支持"));
        verifyNoInteractions(diffManager, batchManager);
    }

    @Test
    void handleDiff_whenDiffNotExist_throwsParamError() {
        when(diffManager.getById(5L)).thenReturn(null);

        BusinessException ex = assertThrows(BusinessException.class, () -> reconService.handleDiff(
                handleForm(5L, ReconDiffHandleStatusEnum.HANDLED.getCode(), "已补账"), 66L));
        assertTrue(ex.getMessage().contains("差异记录不存在"));
        verify(diffManager, never()).handleCas(anyLong(), any(), any(), anyLong());
        verifyNoInteractions(batchManager);
    }

    // ---------------------------------- 管理端查询 ----------------------------------

    @Test
    void queryDiffPage_whenBatchIdMissing_throwsBusinessException() {
        BusinessException ex = assertThrows(BusinessException.class,
                () -> reconService.queryDiffPage(new ReconDiffQueryForm()));
        assertTrue(ex.getMessage().contains("批次id不能为空"));
        verifyNoInteractions(diffManager);
    }

    // ---------------------------------- 数据构造 ----------------------------------

    /**
     * 渠道可用：当前渠道为 MOCK（批次渠道标识取 channelCode）
     */
    private void givenChannel() {
        when(paymentService.currentChannel()).thenReturn(channel);
        when(channel.channel()).thenReturn(PayChannelEnum.MOCK);
    }

    private ChannelBillDTO channelBill(PayBizTypeEnum bizType, String bizNo, String payee, int amountFen) {
        ChannelBillDTO bill = new ChannelBillDTO();
        bill.setChannelBillNo("CH" + bizNo);
        bill.setBizType(bizType.getCode());
        bill.setBizNo(bizNo);
        bill.setPayeeAccountNo(payee);
        bill.setAmountFen(amountFen);
        bill.setChannel(PayChannelEnum.MOCK.getChannelCode());
        bill.setTradeTime(BILL_DATE.atTime(10, 0));
        return bill;
    }

    private LedgerVoucherEntity voucher(PayBizTypeEnum bizType, String bizNo, String payee, int amountFen) {
        LedgerVoucherEntity voucher = new LedgerVoucherEntity();
        voucher.setVoucherNo("V" + bizNo);
        voucher.setBizType(bizType);
        voucher.setBizNo(bizNo);
        voucher.setOrderNo(bizNo);
        voucher.setPayeeAccountNo(payee);
        voucher.setAmountFen(amountFen);
        voucher.setBizTime(BILL_DATE.atTime(10, 0));
        return voucher;
    }

    private ReconDiffEntity diff(Long id, Long batchId, String bizNo) {
        ReconDiffEntity diff = new ReconDiffEntity();
        diff.setId(id);
        diff.setBatchId(batchId);
        diff.setBatchNo("RBT1");
        diff.setBizNo(bizNo);
        return diff;
    }

    private ReconDiffHandleForm handleForm(Long diffId, int handleStatus, String handleRemark) {
        ReconDiffHandleForm form = new ReconDiffHandleForm();
        form.setDiffId(diffId);
        form.setHandleStatus(handleStatus);
        form.setHandleRemark(handleRemark);
        return form;
    }

    /**
     * 模拟批次落库回填自增主键（差异明细挂靠批次 id）
     */
    private void stubBatchSaveAssignId(long id) {
        when(batchManager.save(any(ReconBatchEntity.class))).thenAnswer(invocation -> {
            invocation.getArgument(0, ReconBatchEntity.class).setId(id);
            return true;
        });
    }

    /**
     * 捕获本次对账落库的差异明细列表
     */
    @SuppressWarnings("unchecked")
    private List<ReconDiffEntity> savedDiffList() {
        ArgumentCaptor<List<ReconDiffEntity>> diffCaptor = ArgumentCaptor.forClass(List.class);
        verify(diffManager).saveBatch(diffCaptor.capture());
        return diffCaptor.getValue();
    }

    /**
     * 断言本次对账恰好产生一笔差异并返回
     */
    private ReconDiffEntity singleSavedDiff() {
        List<ReconDiffEntity> diffs = savedDiffList();
        assertEquals(1, diffs.size());
        return diffs.get(0);
    }
}
