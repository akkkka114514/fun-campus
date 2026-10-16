package com.akkkka.module.support.pay.manager;

import java.time.LocalDateTime;
import java.util.List;

import org.springframework.stereotype.Service;

import com.akkkka.module.support.pay.constant.PayBizTypeEnum;
import com.akkkka.module.support.pay.dao.LedgerVoucherDao;
import com.akkkka.module.support.pay.domain.entity.LedgerVoucherEntity;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;

/**
 * 记账凭证 Manager
 *
 * @Author akkkka114514
 * @Date 2026-10-16
 * @Copyright akkkka114514
 */
@Service
public class LedgerVoucherManager extends ServiceImpl<LedgerVoucherDao, LedgerVoucherEntity> {

    /**
     * 按业务类型 + 业务单号查询凭证（记账幂等判定）
     */
    public LedgerVoucherEntity getByBiz(PayBizTypeEnum bizType, String bizNo) {
        return this.getOne(
                new LambdaQueryWrapper<LedgerVoucherEntity>()
                        .eq(LedgerVoucherEntity::getBizType, bizType)
                        .eq(LedgerVoucherEntity::getBizNo, bizNo)
                        .eq(LedgerVoucherEntity::getDeletedFlag, false)
        );
    }

    /**
     * 按业务发生时间窗口查询凭证（对账取平台侧账：[begin, end) 左闭右开）
     */
    public List<LedgerVoucherEntity> listByBizTimeWindow(LocalDateTime begin, LocalDateTime end) {
        return this.list(
                new LambdaQueryWrapper<LedgerVoucherEntity>()
                        .ge(LedgerVoucherEntity::getBizTime, begin)
                        .lt(LedgerVoucherEntity::getBizTime, end)
                        .eq(LedgerVoucherEntity::getDeletedFlag, false)
                        .orderByAsc(LedgerVoucherEntity::getId)
        );
    }
}
