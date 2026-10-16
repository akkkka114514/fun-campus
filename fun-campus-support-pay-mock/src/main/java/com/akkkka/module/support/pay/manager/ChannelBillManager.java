package com.akkkka.module.support.pay.manager;

import java.time.LocalDate;
import java.util.List;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;

import com.akkkka.module.support.pay.dao.ChannelBillDao;
import com.akkkka.module.support.pay.domain.entity.ChannelBillEntity;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;

import lombok.extern.slf4j.Slf4j;

/**
 * 渠道账单流水 Manager（渠道侧账本，仅 mock 渠道装配）
 *
 * @Author akkkka114514
 * @Date 2026-10-16
 * @Copyright akkkka114514
 */
@Slf4j
@Service
@ConditionalOnProperty(name = "pay.channel", havingValue = "mock")
public class ChannelBillManager extends ServiceImpl<ChannelBillDao, ChannelBillEntity> {

    /**
     * 渠道受理时记一笔渠道账单（uk_bill_no 兜底幂等：重复受理不产生第二笔）
     */
    public void saveBill(ChannelBillEntity bill) {
        bill.setDeletedFlag(false);
        try {
            this.save(bill);
        } catch (DuplicateKeyException e) {
            log.info("渠道账单已存在，幂等跳过：billNo:{}", bill.getBillNo());
        }
    }

    /**
     * 按渠道交易日期查询账单（对账取渠道侧账：[当天 00:00, 次日 00:00) 左闭右开）
     */
    public List<ChannelBillEntity> listByTradeDate(LocalDate billDate) {
        return this.list(
                new LambdaQueryWrapper<ChannelBillEntity>()
                        .ge(ChannelBillEntity::getTradeTime, billDate.atStartOfDay())
                        .lt(ChannelBillEntity::getTradeTime, billDate.plusDays(1).atStartOfDay())
                        .eq(ChannelBillEntity::getDeletedFlag, false)
                        .orderByAsc(ChannelBillEntity::getId)
        );
    }
}
