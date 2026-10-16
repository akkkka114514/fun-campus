package com.akkkka.module.support.pay.job;

import java.util.List;

import jakarta.annotation.Resource;

import org.springframework.stereotype.Service;

import com.akkkka.module.support.job.core.SmartJob;
import com.akkkka.module.support.pay.constant.PayoutRunTypeEnum;
import com.akkkka.module.support.pay.domain.vo.PayoutBalanceVO;
import com.akkkka.module.support.pay.service.PayoutService;

import lombok.extern.slf4j.Slf4j;

/**
 * 打款结算任务（每日凌晨自动把各主体待结算余额打款出账）
 * <p>
 * 触发时点在渠道对账（03:00）之后：昨日交易已被对账校验，打款基于可信余额；
 * 对每个「主体待结算」正余额的主体全额发起打款（渠道受理后异步回调入账）；
 * 已有打款中单据的主体跳过（防重键约束，等回调流转后再打）
 * <p>
 * 单主体失败不影响其他主体：循环内 catch 记日志继续，失败打款单已留痕（管理端可见并可手动重发）
 *
 * @Author akkkka114514
 * @Date 2026-10-16
 * @Copyright akkkka114514
 */
@Slf4j
@Service
public class PayoutSettleJob implements SmartJob {

    @Resource
    private PayoutService payoutService;

    /**
     * 执行打款结算：扫描各主体可结算余额，逐个全额发起打款
     *
     * @param param 可选参数（未使用）
     * @return 执行结果描述
     */
    @Override
    public String run(String param) {
        List<PayoutBalanceVO> balances = payoutService.queryPayeeBalanceList();
        int success = 0;
        int skip = 0;
        int fail = 0;
        long totalAmountFen = 0;
        for (PayoutBalanceVO balance : balances) {
            if (Boolean.TRUE.equals(balance.getProcessingFlag())) {
                // 该主体已有打款中单据：等回调流转，本轮跳过
                skip++;
                continue;
            }
            try {
                payoutService.runPayout(balance.getPayeeAccountNo(), null, PayoutRunTypeEnum.SCHEDULED);
                success++;
                totalAmountFen += balance.getBalanceFen() == null ? 0 : balance.getBalanceFen();
            } catch (Exception e) {
                fail++;
                log.error("定时打款失败：商户号:{}，可结算余额:{}分", balance.getPayeeAccountNo(), balance.getBalanceFen(), e);
            }
        }
        String summary = String.format("打款结算完成：发起%d笔/%.2f元，跳过%d笔（打款中），失败%d笔；渠道受理后由异步回调入账",
                success, totalAmountFen / 100.0, skip, fail);
        log.info(summary);
        return summary;
    }
}
