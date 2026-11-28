package com.akkkka.admin.module.business.funcampus.activityCanEnrollTribe.service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedList;
import java.util.List;
import java.util.Objects;

import com.akkkka.admin.module.business.funcampus.activityCanEnrollTribe.domain.entity.ActivityCanEnrollTribeEntity;
import com.akkkka.admin.module.business.funcampus.activityCanEnrollGrade.domain.entity.ActivityCanEnrollGradeEntity;
import com.akkkka.admin.module.business.funcampus.activityWithSchedule.domain.form.ActivityWithScheduleAddForm;
import com.akkkka.admin.module.business.funcampus.tribe.service.TribeService;
import com.akkkka.admin.module.business.funcampus.tribe.service.TribeValidator;
import com.akkkka.common.code.SystemErrorCode;
import com.akkkka.common.domain.IdNameVO;
import com.akkkka.common.exception.BusinessException;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.akkkka.admin.module.business.funcampus.activityCanEnrollTribe.dao.ActivityCanEnrollTribeDao;
import com.akkkka.admin.module.business.funcampus.activityCanEnrollTribe.domain.entity.ActivityCanEnrollTribeEntity;
import com.akkkka.admin.module.business.funcampus.activityCanEnrollTribe.domain.form.ActivityCanEnrollTribeAddForm;
import com.akkkka.admin.module.business.funcampus.activityCanEnrollTribe.domain.form.ActivityCanEnrollTribeQueryForm;
import com.akkkka.admin.module.business.funcampus.activityCanEnrollTribe.domain.form.ActivityCanEnrollTribeUpdateForm;
import com.akkkka.admin.module.business.funcampus.activityCanEnrollTribe.domain.vo.ActivityCanEnrollTribeVO;
import com.akkkka.admin.module.business.funcampus.activityCanEnrollTribe.manager.ActivityCanEnrollTribeManager;
import com.akkkka.common.util.SmartBeanUtil;
import com.akkkka.common.util.SmartPageUtil;
import com.akkkka.common.domain.ResponseDTO;
import com.akkkka.common.domain.PageResult;
import com.akkkka.common.domain.ValidateList;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import lombok.AllArgsConstructor;
import org.apache.commons.collections4.CollectionUtils;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import jakarta.annotation.Resource;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 活动能报名的部落 Service
 *
 * @Author akkkka114514
 * @Date 2026-01-15 13:18:01
 * @Copyright akkkka114514
 */

@Slf4j
@Service
@AllArgsConstructor
public class ActivityCanEnrollTribeService {
    private final ActivityCanEnrollTribeManager canEnrollTribeManager;
    private final TransactionTemplate transactionTemplate;
    private final TribeValidator tribeValidator;
    private final TribeService tribeService;

    public List<IdNameVO> getIdNameByActivityId(Long activityId){
        List<ActivityCanEnrollTribeEntity> list = canEnrollTribeManager.list(
                Wrappers.lambdaQuery(ActivityCanEnrollTribeEntity.class)
                        .eq(ActivityCanEnrollTribeEntity::getActivityId,activityId)
                        .eq(ActivityCanEnrollTribeEntity::getDeletedFlag,false)
                        .select(ActivityCanEnrollTribeEntity::getId)
                        .select(ActivityCanEnrollTribeEntity::getCanEnrollTribe)
        );
        if(list.isEmpty()){
            return new ArrayList<>();
        }
        List<IdNameVO> result = new LinkedList<>();
        for(ActivityCanEnrollTribeEntity e:list){
            IdNameVO vo = new IdNameVO();
            vo.setId(e.getCanEnrollTribe());
            vo.setName(tribeService.getNameById(e.getCanEnrollTribe()));
            result.add(vo);
        }
        return result;
    }

    public List<Long> getTribeIdsByActivityId(Long activityId){
        LambdaQueryWrapper<ActivityCanEnrollTribeEntity> qw = new LambdaQueryWrapper<>();
        qw.eq(ActivityCanEnrollTribeEntity::getActivityId,activityId)
            .eq(ActivityCanEnrollTribeEntity::getDeletedFlag,false)
            .select(ActivityCanEnrollTribeEntity::getCanEnrollTribe);
        List<ActivityCanEnrollTribeEntity> list = canEnrollTribeManager.list(qw);
        if(list==null||list.isEmpty()){
            return null;
        }
        return list
                .stream()
                .map(ActivityCanEnrollTribeEntity::getCanEnrollTribe)
                .toList();
    }
    /**
     * 报名部落参数校验（事务外调用）：null 表示不修改、空列表表示清空，均无需校验
     */
    public void validateReplaceIds(List<Long> ids){
        if(ids==null||ids.isEmpty()){
            return;
        }
        tribeValidator.validateTribeIds(ids);
    }

    /**
     * 仅插入报名部落（事务内），校验由调用方前置完成
     */
    public void doSaveBatchTransaction(List<Long> ids,Long activityId){
        if(ids==null||ids.isEmpty()){
            return;
        }
        List<ActivityCanEnrollTribeEntity> list= buildCanEnrollTribe(ids,activityId);
        transactionTemplate.executeWithoutResult(status -> saveBatch(list));
    }

    private void saveBatch(List<ActivityCanEnrollTribeEntity> list){
        if(!canEnrollTribeManager.saveBatch(list)){
            throw new BusinessException(SystemErrorCode.SYSTEM_ERROR);
        }
    }
    public List<ActivityCanEnrollTribeEntity> buildCanEnrollTribe(List<Long> ids,Long activityId){
        List<ActivityCanEnrollTribeEntity> tribeList=new ArrayList<>();
        ids.forEach((id)->{
            ActivityCanEnrollTribeEntity tribe = new ActivityCanEnrollTribeEntity();
            tribe.setId(null);
            tribe.setActivityId(activityId);
            tribe.setCanEnrollTribe(id);
            tribe.setCreateTime(LocalDateTime.now());
            tribe.setUpdateTime(LocalDateTime.now());
            tribe.setDeletedFlag(false);

            tribeList.add(tribe);
        });
        return tribeList;
    }

    //量不大，直接删掉原来的再添加现在的；删除与插入共用同一事务，避免中途失败留下空配置
    public void doUpdateBatchTransaction(List<Long> tribeIds,Long activityId){
        if(Objects.isNull(tribeIds)||tribeIds.isEmpty()){
            return;
        }
        List<ActivityCanEnrollTribeEntity> list= buildCanEnrollTribe(tribeIds,activityId);
        transactionTemplate.executeWithoutResult(status -> {
            deleteBatch(activityId);
            saveBatch(list);
        });
    }

    /**
     * 仅逻辑删除报名部落（事务内调用）
     */
    public void doDeleteBatchTransaction(Long activityId){
        transactionTemplate.executeWithoutResult(status -> deleteBatch(activityId));
    }

    private void deleteBatch(Long activityId){
        LambdaQueryWrapper<ActivityCanEnrollTribeEntity> qw=
                new LambdaQueryWrapper<>();
        qw.select(ActivityCanEnrollTribeEntity::getId)
                .eq(ActivityCanEnrollTribeEntity::getActivityId, activityId)
                .eq(ActivityCanEnrollTribeEntity::getDeletedFlag,false);
        List<ActivityCanEnrollTribeEntity> list = canEnrollTribeManager.list(qw);
        // 空集合调用 updateBatchById 返回 false，会误报系统错误；无配置行本就无需删除
        if(list.isEmpty()){
            return;
        }
        for(ActivityCanEnrollTribeEntity e:list){
            e.setDeletedFlag(true);
        }
        if(!canEnrollTribeManager.updateBatchById(list)){
            throw new BusinessException(SystemErrorCode.SYSTEM_ERROR);
        }
    }

    /**
     * 分页查询
     */
    public PageResult<ActivityCanEnrollTribeVO> queryPage(ActivityCanEnrollTribeQueryForm queryForm) {
        Page<ActivityCanEnrollTribeVO> page = new Page<>(queryForm.getPageNum(), queryForm.getPageSize());
        List<ActivityCanEnrollTribeVO> list = canEnrollTribeManager.getBaseMapper().queryPage(page, queryForm);
        return SmartPageUtil.convert2PageResult(page, list);
    }

    /**
     * 添加
     */
    public ResponseDTO<String> add(ActivityCanEnrollTribeAddForm addForm) {
        ActivityCanEnrollTribeEntity entity = SmartBeanUtil.copy(addForm, ActivityCanEnrollTribeEntity.class);
        entity.setId(null);
        entity.setDeletedFlag(false);
        canEnrollTribeManager.save(entity);
        return ResponseDTO.ok();
    }

    /**
     * 更新
     */
    public ResponseDTO<String> update(ActivityCanEnrollTribeUpdateForm updateForm) {
        ActivityCanEnrollTribeEntity entity = SmartBeanUtil.copy(updateForm, ActivityCanEnrollTribeEntity.class);
        canEnrollTribeManager.updateById(entity);
        return ResponseDTO.ok();
    }

    /**
     * 批量删除
     */
    public ResponseDTO<String> batchDelete(ValidateList<Long> idList) {
        if (CollectionUtils.isEmpty(idList)) {
            return ResponseDTO.ok();
        }
        canEnrollTribeManager.getBaseMapper().batchUpdateDeleted(idList, true);
        return ResponseDTO.ok();
    }

    /**
     * 单个删除
     */
    public ResponseDTO<String> delete(Long id) {
        if (id == null) {
            return ResponseDTO.ok();
        }
        canEnrollTribeManager.getBaseMapper().updateDeleted(id, true);
        return ResponseDTO.ok();
    }
}
