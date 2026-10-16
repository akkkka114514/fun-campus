package com.akkkka.module.support.pay.job;

import java.time.LocalDate;

import jakarta.annotation.Resource;

import org.springframework.stereotype.Service;

import com.akkkka.module.support.job.core.SmartJob;
import com.akkkka.module.support.pay.constant.ReconRunTypeEnum;
import com.akkkka.module.support.pay.domain.vo.ReconRunResultVO;
import com.akkkka.module.support.pay.service.ReconService;

import lombok.extern.slf4j.Slf4j;

/**
 * 渠道对账任务（每日凌晨对昨日账）
 * <p>
 * 对账日期取「昨天」：渠道账单按渠道侧交易时间归日，凌晨触发时昨日账单已全部落定；
 * 当天交易可能仍在跨日回调（如 23:59 发起 00:01 完成），当天对账会误报差异，故不纳入
 * <p>
 * 渠道账单下载失败时任务抛异常：框架记录本次执行失败，次日/人工补对覆盖——
 * 宁可对账失败告警，绝不生成假差异
 *
 * @Author akkkka114514
 * @Date 2026-10-16
 * @Copyright akkkka114514
 */
@Slf4j
@Service
public class LedgerReconJob implements SmartJob {

    @Resource
    private ReconService reconService;

    /**
     * 执行对账：对昨日渠道账单
     *
     * @param param 可选参数（未使用）
     * @return 执行结果描述
     */
    @Override
    public String run(String param) {
        LocalDate billDate = LocalDate.now().minusDays(1);
        ReconRunResultVO result = reconService.runReconcile(billDate, ReconRunTypeEnum.SCHEDULED);
        return String.format("对账完成：日期%s，批次%s，平台%d笔/%.2f元，渠道%d笔/%.2f元，差异%d笔，状态%s",
                result.getBillDate(), result.getBatchNo(),
                result.getPlatformCount(), result.getPlatformAmountFen() / 100.0,
                result.getChannelCount(), result.getChannelAmountFen() / 100.0,
                result.getDiffCount(), result.getStatusName());
    }
}
