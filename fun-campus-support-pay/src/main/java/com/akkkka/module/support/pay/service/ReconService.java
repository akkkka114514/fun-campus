package com.akkkka.module.support.pay.service;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.akkkka.common.code.UserErrorCode;
import com.akkkka.common.domain.PageResult;
import com.akkkka.common.exception.BusinessException;
import com.akkkka.common.util.SmartPageUtil;
import com.akkkka.common.util.SmartStringUtil;
import com.akkkka.module.support.pay.channel.PaymentChannel;
import com.akkkka.module.support.pay.constant.PayBizTypeEnum;
import com.akkkka.module.support.pay.constant.ReconBatchStatusEnum;
import com.akkkka.module.support.pay.constant.ReconDiffHandleStatusEnum;
import com.akkkka.module.support.pay.constant.ReconDiffTypeEnum;
import com.akkkka.module.support.pay.constant.ReconRunTypeEnum;
import com.akkkka.module.support.pay.domain.dto.ChannelBillDTO;
import com.akkkka.module.support.pay.domain.entity.LedgerVoucherEntity;
import com.akkkka.module.support.pay.domain.entity.ReconBatchEntity;
import com.akkkka.module.support.pay.domain.entity.ReconDiffEntity;
import com.akkkka.module.support.pay.domain.form.ReconBatchQueryForm;
import com.akkkka.module.support.pay.domain.form.ReconDiffHandleForm;
import com.akkkka.module.support.pay.domain.form.ReconDiffQueryForm;
import com.akkkka.module.support.pay.domain.vo.ReconBatchVO;
import com.akkkka.module.support.pay.domain.vo.ReconDiffVO;
import com.akkkka.module.support.pay.domain.vo.ReconRunResultVO;
import com.akkkka.module.support.pay.manager.LedgerVoucherManager;
import com.akkkka.module.support.pay.manager.ReconBatchManager;
import com.akkkka.module.support.pay.manager.ReconDiffManager;
import com.akkkka.module.support.pay.util.PayNoUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;

import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * 对账服务：渠道账单 vs 平台记账凭证，逐笔比对 + 差异处理闭环
 * <p>
 * 对账口径：以「bizType + bizNo」为匹配键逐笔核对（覆盖支付/退款/打款全部流水）——
 * 1. 渠道有平台无：渠道收了钱平台没记账（回调丢失/掉单），必须补账；
 * 2. 平台有渠道无：平台记了账渠道没有流水（虚假入账），必须排查；
 * 3. 金额不一致：同一笔业务两侧金额不同（资损风险最高）；
 * 4. 收款商户号不一致：串户（钱进了别的商户）
 * <p>
 * 时间口径：两侧都按「渠道侧交易时间」圈日（[billDate 00:00, 次日 00:00) 左闭右开），
 * 平台凭证的 biz_time 在记账时取回调携带的渠道交易时间，因此跨日不会误报差异
 * <p>
 * 批次策略：每次对账生成独立批次（允许补对同一日期），差异随批次留痕；
 * 差异人工处理闭环（已处理/已忽略 + 备注留痕），全部处理完毕批次流转「差异已处理」
 * <p>
 * 失败语义：渠道账单下载失败时直接抛异常——绝不把「渠道无账单」当成「渠道无交易」，
 * 避免生成全量单边假差异污染账务
 *
 * @Author akkkka114514
 * @Date 2026-10-16
 * @Copyright akkkka114514
 */
@Slf4j
@Service
@AllArgsConstructor
public class ReconService {

    private final PaymentService paymentService;

    private final LedgerVoucherManager voucherManager;

    private final ReconBatchManager batchManager;

    private final ReconDiffManager diffManager;

    // ==================== 对账执行 ====================

    /**
     * 手动对账（管理端指定日期补对）
     */
    public ReconRunResultVO runManual(LocalDate billDate) {
        if (billDate.isAfter(LocalDate.now())) {
            throw new BusinessException(UserErrorCode.PARAM_ERROR, "对账日期不能晚于今天");
        }
        return runReconcile(billDate, ReconRunTypeEnum.MANUAL);
    }

    /**
     * 执行对账（定时任务与管理端手动共用入口）
     * <p>
     * 渠道账单下载失败/网络异常直接抛出：不落批次、不产生假差异，保留重试机会；
     * 批次与差异明细在同一事务落库，要么整批可见要么整批不可见
     */
    @Transactional(rollbackFor = Exception.class)
    public ReconRunResultVO runReconcile(LocalDate billDate, ReconRunTypeEnum runType) {
        PaymentChannel channel = paymentService.currentChannel();
        // 渠道账：渠道侧账本（mock 读 channel_bill 表；真实渠道为对账单文件解析）
        List<ChannelBillDTO> channelBills = channel.downloadBill(billDate);
        // 平台账：记账凭证按渠道交易时间圈日
        List<LedgerVoucherEntity> vouchers = voucherManager.listByBizTimeWindow(
                billDate.atStartOfDay(), billDate.plusDays(1).atStartOfDay());

        // 匹配键：bizType:bizNo（与记账幂等键同构，两侧一笔最多对一笔；打款流水同键自动纳入核对）
        Map<String, ChannelBillDTO> channelMap = new HashMap<>();
        for (ChannelBillDTO bill : channelBills) {
            String key = matchKey(bill.getBizType(), bill.getBizNo());
            if (channelMap.putIfAbsent(key, bill) != null) {
                // 渠道侧同键多笔属渠道数据异常，保留首笔并告警
                log.warn("渠道账单存在重复业务键：key:{}，billNo:{}", key, bill.getChannelBillNo());
            }
        }
        Map<String, LedgerVoucherEntity> platformMap = new HashMap<>();
        for (LedgerVoucherEntity voucher : vouchers) {
            platformMap.put(matchKey(voucher.getBizType() == null ? null : voucher.getBizType().getCode(), voucher.getBizNo()), voucher);
        }

        List<ReconDiffEntity> diffList = compare(channelMap, platformMap);

        // 汇总：单边账也计入各自账本合计（对账维度统计的是"发生过的事实"）
        long platformAmount = vouchers.stream().mapToLong(v -> v.getAmountFen() == null ? 0 : v.getAmountFen()).sum();
        long channelAmount = channelBills.stream().mapToLong(b -> b.getAmountFen() == null ? 0 : b.getAmountFen()).sum();

        ReconBatchEntity batch = new ReconBatchEntity();
        batch.setBatchNo(PayNoUtil.generate(PayNoUtil.RECON_BATCH_PREFIX));
        batch.setChannel(channel.channel().getChannelCode());
        batch.setBillDate(billDate);
        batch.setPlatformCount(vouchers.size());
        batch.setPlatformAmountFen(platformAmount);
        batch.setChannelCount(channelBills.size());
        batch.setChannelAmountFen(channelAmount);
        batch.setDiffCount(diffList.size());
        batch.setStatus(diffList.isEmpty() ? ReconBatchStatusEnum.BALANCED : ReconBatchStatusEnum.HAS_DIFF);
        batch.setRunType(runType);
        batch.setDeletedFlag(false);
        batchManager.save(batch);

        if (!diffList.isEmpty()) {
            diffList.forEach(diff -> {
                diff.setBatchId(batch.getId());
                diff.setBatchNo(batch.getBatchNo());
                diff.setBillDate(billDate);
                diff.setHandleStatus(ReconDiffHandleStatusEnum.PENDING);
                diff.setDeletedFlag(false);
            });
            diffManager.saveBatch(diffList);
        }

        log.info("对账完成：批次:{}，日期:{}，渠道:{}，平台{}笔/{}分，渠道{}笔/{}分，差异{}笔",
                batch.getBatchNo(), billDate, batch.getChannel(), vouchers.size(), platformAmount,
                channelBills.size(), channelAmount, diffList.size());
        return toRunResultVO(batch);
    }

    /**
     * 逐笔比对：单边账（渠道有平台无 / 平台有渠道无）+ 属性差异（金额 / 商户号）
     * <p>
     * 金额与商户号都不一致时只记「金额不一致」一条：金额差异是处理的第一优先级，
     * 两侧商户号已随差异记录携带，处理人可一并核对
     */
    private List<ReconDiffEntity> compare(Map<String, ChannelBillDTO> channelMap,
                                          Map<String, LedgerVoucherEntity> platformMap) {
        List<ReconDiffEntity> diffList = new ArrayList<>();
        // 渠道有平台无
        for (Map.Entry<String, ChannelBillDTO> entry : channelMap.entrySet()) {
            if (!platformMap.containsKey(entry.getKey())) {
                diffList.add(buildDiff(ReconDiffTypeEnum.CHANNEL_ONLY, entry.getValue(), null));
            }
        }
        // 平台有渠道无 / 金额不一致 / 商户号不一致
        for (Map.Entry<String, LedgerVoucherEntity> entry : platformMap.entrySet()) {
            LedgerVoucherEntity voucher = entry.getValue();
            ChannelBillDTO bill = channelMap.get(entry.getKey());
            if (bill == null) {
                diffList.add(buildDiff(ReconDiffTypeEnum.PLATFORM_ONLY, null, voucher));
                continue;
            }
            if (!Objects.equals(voucher.getAmountFen(), bill.getAmountFen())) {
                diffList.add(buildDiff(ReconDiffTypeEnum.AMOUNT_MISMATCH, bill, voucher));
                continue;
            }
            if (!Objects.equals(voucher.getPayeeAccountNo(), bill.getPayeeAccountNo())) {
                diffList.add(buildDiff(ReconDiffTypeEnum.PAYEE_MISMATCH, bill, voucher));
            }
        }
        return diffList;
    }

    /**
     * 组装差异记录：单边账只填对应侧字段，另一侧为 null 便于前端对照展示
     */
    private ReconDiffEntity buildDiff(ReconDiffTypeEnum diffType, ChannelBillDTO bill, LedgerVoucherEntity voucher) {
        ReconDiffEntity diff = new ReconDiffEntity();
        diff.setDiffType(diffType);
        if (voucher != null) {
            diff.setBizType(voucher.getBizType());
            diff.setBizNo(voucher.getBizNo());
            diff.setPlatformAmountFen(voucher.getAmountFen());
            diff.setPlatformPayeeNo(voucher.getPayeeAccountNo());
        }
        if (bill != null) {
            if (diff.getBizType() == null) {
                diff.setBizType(PayBizTypeEnum.fromCode(bill.getBizType()));
                diff.setBizNo(bill.getBizNo());
            }
            diff.setChannelAmountFen(bill.getAmountFen());
            diff.setChannelPayeeNo(bill.getPayeeAccountNo());
            diff.setChannelBillNo(bill.getChannelBillNo());
        }
        return diff;
    }

    /**
     * 匹配键：bizType:bizNo（支付/退款/打款单号空间不同，bizType 前缀避免串号）
     */
    private String matchKey(Integer bizType, String bizNo) {
        return bizType + ":" + bizNo;
    }

    // ==================== 差异处理（人工闭环） ====================

    /**
     * 处理差异：已处理 / 已忽略 + 备注留痕
     * <p>
     * CAS 保证仅「待处理」可流转（防并发重复处理）；处理完最后一笔待处理差异后，
     * 批次状态「有差异」→「差异已处理」闭环（批次侧同样 CAS，防并发重复流转）
     */
    @Transactional(rollbackFor = Exception.class)
    public void handleDiff(ReconDiffHandleForm handleForm, Long operatorId) {
        ReconDiffHandleStatusEnum targetStatus = ReconDiffHandleStatusEnum.fromCode(handleForm.getHandleStatus());
        if (targetStatus != ReconDiffHandleStatusEnum.HANDLED && targetStatus != ReconDiffHandleStatusEnum.IGNORED) {
            throw new BusinessException(UserErrorCode.PARAM_ERROR, "处理动作仅支持：已处理/已忽略");
        }
        ReconDiffEntity diff = diffManager.getById(handleForm.getDiffId());
        if (diff == null || Boolean.TRUE.equals(diff.getDeletedFlag())) {
            throw new BusinessException(UserErrorCode.PARAM_ERROR, "差异记录不存在");
        }
        if (!diffManager.handleCas(diff.getId(), targetStatus, handleForm.getHandleRemark(), operatorId)) {
            throw new BusinessException(UserErrorCode.PARAM_ERROR, "差异已处理，请勿重复操作");
        }
        // 批次闭环判定：全部差异处理完毕 → 差异已处理
        if (diffManager.countPendingByBatchId(diff.getBatchId()) == 0) {
            batchManager.update(
                    new LambdaUpdateWrapper<ReconBatchEntity>()
                            .eq(ReconBatchEntity::getId, diff.getBatchId())
                            .eq(ReconBatchEntity::getStatus, ReconBatchStatusEnum.HAS_DIFF)
                            .set(ReconBatchEntity::getStatus, ReconBatchStatusEnum.DIFF_HANDLED)
            );
        }
        log.info("对账差异处理完成：diffId:{}，batchNo:{}，bizNo:{}，处理动作:{}，操作人:{}",
                diff.getId(), diff.getBatchNo(), diff.getBizNo(), targetStatus.getLabel(), operatorId);
    }

    // ==================== 管理端查询 ====================

    /**
     * 批次分页查询（管理端）
     */
    @SuppressWarnings("unchecked")
    public PageResult<ReconBatchVO> queryBatchPage(ReconBatchQueryForm queryForm) {
        Page<ReconBatchEntity> page = (Page<ReconBatchEntity>) SmartPageUtil.convert2PageQuery(queryForm);
        ReconBatchStatusEnum status = ReconBatchStatusEnum.fromCode(queryForm.getStatus());
        LambdaQueryWrapper<ReconBatchEntity> wrapper = new LambdaQueryWrapper<ReconBatchEntity>()
                .eq(SmartStringUtil.isNotEmpty(queryForm.getChannel()), ReconBatchEntity::getChannel, queryForm.getChannel())
                .eq(queryForm.getBillDate() != null, ReconBatchEntity::getBillDate, queryForm.getBillDate())
                .ge(queryForm.getBeginDate() != null, ReconBatchEntity::getBillDate, queryForm.getBeginDate())
                .le(queryForm.getEndDate() != null, ReconBatchEntity::getBillDate, queryForm.getEndDate())
                .eq(status != null, ReconBatchEntity::getStatus, status)
                .eq(ReconBatchEntity::getDeletedFlag, false)
                .orderByDesc(ReconBatchEntity::getId);
        Page<ReconBatchEntity> result = batchManager.page(page, wrapper);
        List<ReconBatchVO> list = result.getRecords().stream().map(this::toBatchVO).toList();
        return SmartPageUtil.convert2PageResult(result, list);
    }

    /**
     * 差异分页查询（管理端，按批次查看差异明细）
     */
    @SuppressWarnings("unchecked")
    public PageResult<ReconDiffVO> queryDiffPage(ReconDiffQueryForm queryForm) {
        if (queryForm.getBatchId() == null) {
            throw new BusinessException(UserErrorCode.PARAM_ERROR, "批次id不能为空");
        }
        Page<ReconDiffEntity> page = (Page<ReconDiffEntity>) SmartPageUtil.convert2PageQuery(queryForm);
        ReconDiffTypeEnum diffType = ReconDiffTypeEnum.fromCode(queryForm.getDiffType());
        ReconDiffHandleStatusEnum handleStatus = ReconDiffHandleStatusEnum.fromCode(queryForm.getHandleStatus());
        LambdaQueryWrapper<ReconDiffEntity> wrapper = new LambdaQueryWrapper<ReconDiffEntity>()
                .eq(ReconDiffEntity::getBatchId, queryForm.getBatchId())
                .eq(diffType != null, ReconDiffEntity::getDiffType, diffType)
                .eq(handleStatus != null, ReconDiffEntity::getHandleStatus, handleStatus)
                .eq(SmartStringUtil.isNotEmpty(queryForm.getBizNo()), ReconDiffEntity::getBizNo, queryForm.getBizNo())
                .eq(ReconDiffEntity::getDeletedFlag, false)
                .orderByAsc(ReconDiffEntity::getId);
        Page<ReconDiffEntity> result = diffManager.page(page, wrapper);
        List<ReconDiffVO> list = result.getRecords().stream().map(this::toDiffVO).toList();
        return SmartPageUtil.convert2PageResult(result, list);
    }

    private ReconRunResultVO toRunResultVO(ReconBatchEntity batch) {
        ReconRunResultVO vo = new ReconRunResultVO();
        vo.setBatchId(batch.getId());
        vo.setBatchNo(batch.getBatchNo());
        vo.setBillDate(batch.getBillDate());
        vo.setPlatformCount(batch.getPlatformCount());
        vo.setPlatformAmountFen(batch.getPlatformAmountFen());
        vo.setChannelCount(batch.getChannelCount());
        vo.setChannelAmountFen(batch.getChannelAmountFen());
        vo.setDiffCount(batch.getDiffCount());
        ReconBatchStatusEnum status = batch.getStatus();
        vo.setStatus(status == null ? null : status.getCode());
        vo.setStatusName(status == null ? null : status.getLabel());
        return vo;
    }

    private ReconBatchVO toBatchVO(ReconBatchEntity batch) {
        ReconBatchVO vo = new ReconBatchVO();
        vo.setId(batch.getId());
        vo.setBatchNo(batch.getBatchNo());
        vo.setChannel(batch.getChannel());
        vo.setBillDate(batch.getBillDate());
        vo.setPlatformCount(batch.getPlatformCount());
        vo.setPlatformAmountFen(batch.getPlatformAmountFen());
        vo.setChannelCount(batch.getChannelCount());
        vo.setChannelAmountFen(batch.getChannelAmountFen());
        vo.setDiffCount(batch.getDiffCount());
        ReconBatchStatusEnum status = batch.getStatus();
        vo.setStatus(status == null ? null : status.getCode());
        vo.setStatusName(status == null ? null : status.getLabel());
        ReconRunTypeEnum runType = batch.getRunType();
        vo.setRunType(runType == null ? null : runType.getCode());
        vo.setRunTypeName(runType == null ? null : runType.getLabel());
        vo.setCreateTime(batch.getCreateTime());
        return vo;
    }

    private ReconDiffVO toDiffVO(ReconDiffEntity diff) {
        ReconDiffVO vo = new ReconDiffVO();
        vo.setId(diff.getId());
        vo.setBatchId(diff.getBatchId());
        vo.setBatchNo(diff.getBatchNo());
        vo.setBillDate(diff.getBillDate());
        ReconDiffTypeEnum diffType = diff.getDiffType();
        vo.setDiffType(diffType == null ? null : diffType.getCode());
        vo.setDiffTypeName(diffType == null ? null : diffType.getLabel());
        PayBizTypeEnum bizType = diff.getBizType();
        vo.setBizType(bizType == null ? null : bizType.getCode());
        vo.setBizTypeName(bizType == null ? null : bizType.getLabel());
        vo.setBizNo(diff.getBizNo());
        vo.setPlatformAmountFen(diff.getPlatformAmountFen());
        vo.setChannelAmountFen(diff.getChannelAmountFen());
        vo.setPlatformPayeeNo(diff.getPlatformPayeeNo());
        vo.setChannelPayeeNo(diff.getChannelPayeeNo());
        vo.setChannelBillNo(diff.getChannelBillNo());
        ReconDiffHandleStatusEnum handleStatus = diff.getHandleStatus();
        vo.setHandleStatus(handleStatus == null ? null : handleStatus.getCode());
        vo.setHandleStatusName(handleStatus == null ? null : handleStatus.getLabel());
        vo.setHandleRemark(diff.getHandleRemark());
        vo.setHandleTime(diff.getHandleTime());
        vo.setHandleBy(diff.getHandleBy());
        vo.setCreateTime(diff.getCreateTime());
        return vo;
    }
}
