package com.akkkka.module.support.pay.dao;

import org.apache.ibatis.annotations.Mapper;

import com.akkkka.module.support.pay.domain.entity.LedgerEntryEntity;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;

/**
 * 记账分录 Dao
 *
 * @Author akkkka114514
 * @Date 2026-10-16
 * @Copyright akkkka114514
 */
@Mapper
public interface LedgerEntryDao extends BaseMapper<LedgerEntryEntity> {
}
