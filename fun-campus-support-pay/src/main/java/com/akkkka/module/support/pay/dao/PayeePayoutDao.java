package com.akkkka.module.support.pay.dao;

import org.apache.ibatis.annotations.Mapper;

import com.akkkka.module.support.pay.domain.entity.PayeePayoutEntity;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;

/**
 * 打款单 Dao
 *
 * @Author akkkka114514
 * @Date 2026-10-16
 * @Copyright akkkka114514
 */
@Mapper
public interface PayeePayoutDao extends BaseMapper<PayeePayoutEntity> {
}
