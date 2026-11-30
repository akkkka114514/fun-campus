package com.akkkka.module.support.pay.channel;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.akkkka.module.support.pay.constant.PayBizTypeEnum;
import com.akkkka.module.support.pay.constant.PayChannelEnum;
import com.akkkka.module.support.pay.domain.entity.ChannelBillEntity;
import com.akkkka.module.support.pay.manager.ChannelBillManager;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

/**
 * Mock 渠道订单簿 单元测试
 * <p>
 * 覆盖：预支付单幂等（同订单重复 prepay 返回同一单）、收款商户号落簿、不同订单独立、
 * 渠道侧标记已支付（幂等）+ 渠道账单落库（tradeTime 与渠道支付时间同源，重复受理不重复落账）
 *
 * @Author akkkka114514
 * @Date 2026-10-02
 */
@ExtendWith(MockitoExtension.class)
public class MockChannelLedgerTest {

    @Mock
    private ChannelBillManager channelBillManager;

    private MockChannelLedger ledger;

    @BeforeEach
    void setUp() {
        ledger = new MockChannelLedger(channelBillManager);
    }

    @Test
    void createPrepay_whenSameOrderNo_returnsSamePrepayOrder() {
        MockChannelLedger.MockPrepayOrder first = ledger.createPrepay("AO1", 100, "MCH1000001");
        MockChannelLedger.MockPrepayOrder second = ledger.createPrepay("AO1", 100, "MCH1000001");

        // 同订单重复 prepay 幂等：返回同一预支付单（真实渠道语义）
        assertSame(first, second);
        assertNotNull(ledger.getByPrepayId(first.getPrepayId()));
        assertNull(first.getPayTime());
        assertNull(first.getChannelOrderNo());
        // 收款商户号同步落簿，后续回调需与之匹配
        assertEquals("MCH1000001", first.getPayeeAccountNo());
        // 未支付不产生渠道账单
        verify(channelBillManager, never()).saveBill(any());
    }

    @Test
    void createPrepay_whenDifferentOrderNo_returnsDifferentPrepayId() {
        assertNotEquals(ledger.createPrepay("AO1", 100, "MCH1000001").getPrepayId(),
                ledger.createPrepay("AO2", 100, "MCH1000001").getPrepayId());
    }

    @Test
    void markPaid_whenFirstTime_marksAndRecordsChannelBill() {
        MockChannelLedger.MockPrepayOrder prepay = ledger.createPrepay("AO1", 100, "MCH1000001");

        assertTrue(ledger.markPaid(prepay.getPrepayId()));
        assertNotNull(prepay.getPayTime());
        assertEquals("MOCKPAYAO1", prepay.getChannelOrderNo());

        // 渠道侧收款完成即落渠道账单（无论后续回调是否投递/丢失——回调丢失正是对账要发现的缺口）
        ArgumentCaptor<ChannelBillEntity> billCaptor = ArgumentCaptor.forClass(ChannelBillEntity.class);
        verify(channelBillManager).saveBill(billCaptor.capture());
        ChannelBillEntity bill = billCaptor.getValue();
        assertEquals("MOCKPAYAO1", bill.getBillNo());
        assertEquals(PayBizTypeEnum.PAY, bill.getBizType());
        assertEquals("AO1", bill.getBizNo());
        assertEquals("MCH1000001", bill.getPayeeAccountNo());
        assertEquals(100, bill.getAmountFen());
        assertEquals(PayChannelEnum.MOCK.getChannelCode(), bill.getChannel());
        // tradeTime 与渠道支付时间同源（与回调携带 payTime 一致，对账归账口径）
        assertEquals(prepay.getPayTime(), bill.getTradeTime());

        // 重复受理幂等：不重复落账单
        assertFalse(ledger.markPaid(prepay.getPrepayId()));
        verify(channelBillManager, times(1)).saveBill(any());
    }

    @Test
    void markPaid_whenPrepayNotExist_returnsFalse() {
        assertFalse(ledger.markPaid("MOCKPRE_NOT_EXIST"));
        assertNull(ledger.getByOrderNo("AO1"));
        verify(channelBillManager, never()).saveBill(any());
    }
}
