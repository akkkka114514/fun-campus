package com.akkkka.admin.module.business.funcampus.activityCanEnrollGrade.service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedList;
import java.util.List;
import java.util.Objects;

import com.akkkka.admin.module.business.funcampus.activityCanEnrollGrade.domain.entity.ActivityCanEnrollGradeEntity;
import com.akkkka.admin.module.business.funcampus.activityWithSchedule.domain.form.ActivityWithScheduleAddForm;
import com.akkkka.admin.module.business.funcampus.gradeInfo.service.GradeInfoService;
import com.akkkka.admin.module.business.funcampus.gradeInfo.service.GradeInfoValidator;
import com.akkkka.common.code.SystemErrorCode;
import com.akkkka.common.domain.IdNameVO;
import com.akkkka.common.exception.BusinessException;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.akkkka.admin.module.business.funcampus.activityCanEnrollGrade.dao.ActivityCanEnrollGradeDao;
import com.akkkka.admin.module.business.funcampus.activityCanEnrollGrade.domain.entity.ActivityCanEnrollGradeEntity;
import com.akkkka.admin.module.business.funcampus.activityCanEnrollGrade.domain.form.ActivityCanEnrollGradeAddForm;
import com.akkkka.admin.module.business.funcampus.activityCanEnrollGrade.domain.form.ActivityCanEnrollGradeQueryForm;
import com.akkkka.admin.module.business.funcampus.activityCanEnrollGrade.domain.form.ActivityCanEnrollGradeUpdateForm;
import com.akkkka.admin.module.business.funcampus.activityCanEnrollGrade.domain.vo.ActivityCanEnrollGradeVO;
import com.akkkka.admin.module.business.funcampus.activityCanEnrollGrade.manager.ActivityCanEnrollGradeManager;
import com.akkkka.common.domain.ValidateList;
import com.akkkka.common.util.SmartBeanUtil;
import com.akkkka.common.util.SmartPageUtil;
import com.akkkka.common.domain.ResponseDTO;
import com.akkkka.common.domain.PageResult;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import lombok.AllArgsConstructor;
import org.apache.commons.collections4.CollectionUtils;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import jakarta.annotation.Resource;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 活动能报名的年级 Service
 *
 * @Author akkkka114514
 * @Date 2026-01-13 15:42:17
 * @Copyright akkkka114514
 */

@Slf4j
@Service
@AllArgsConstructor
public class ActivityCanEnrollGradeService {
    private final ActivityCanEnrollGradeManager canEnrollGradeManager;
    private final TransactionTemplate transactionTemplate;
    private final GradeInfoValidator gradeValidator;
    private final GradeInfoService gradeInfoService;

    public List<IdNameVO> getIdNameByActivityId(Long activityId){
        List<ActivityCanEnrollGradeEntity> list = canEnrollGradeManager.list(
                Wrappers.lambdaQuery(ActivityCanEnrollGradeEntity.class)
                        .eq(ActivityCanEnrollGradeEntity::getActivityId,activityId)
                        .eq(ActivityCanEnrollGradeEntity::getDeletedFlag,false)
                        .select(ActivityCanEnrollGradeEntity::getCanEnrollGrade)
        );
        if(list.isEmpty()){
            return new ArrayList<>();
        }
        List<IdNameVO> result = new LinkedList<>();
        for(ActivityCanEnrollGradeEntity e:list){
            IdNameVO vo =  new IdNameVO();
            vo.setId(e.getCanEnrollGrade());
            vo.setName(gradeInfoService.getNameById(e.getCanEnrollGrade()));

            result.add(vo);
        }
        return result;
    }

    public List<Long> getGradeIdByActivityId(Long activityId){
        LambdaQueryWrapper<ActivityCanEnrollGradeEntity> qw = new LambdaQueryWrapper<>();
        qw.eq(ActivityCanEnrollGradeEntity::getActivityId,activityId)
            .eq(ActivityCanEnrollGradeEntity::getDeletedFlag,false)
            .select(ActivityCanEnrollGradeEntity::getCanEnrollGrade);
        List<ActivityCanEnrollGradeEntity> list = canEnrollGradeManager.list(qw);
        if(list==null || list.isEmpty()){
            return null;
        }
        return list
                .stream()
                .map(ActivityCanEnrollGradeEntity::getCanEnrollGrade)
                .toList();
    }

    /**
     * 报名年级参数校验（事务外调用）：null 表示不修改、空列表表示清空，均无需校验
     */
    public void validateReplaceIds(List<Long> ids){
        if(ids==null||ids.isEmpty()){
            return;
        }
        gradeValidator.validateGradeIds(ids);
    }

    /**
     * 仅插入报名年级（事务内），校验由调用方前置完成
     */
    public void doSaveBatchTransaction(List<Long> ids,Long activityId){
        if(ids==null||ids.isEmpty()){
            return;
        }
        List<ActivityCanEnrollGradeEntity> list = buildCanEnrollGrade(ids,activityId);
        transactionTemplate.executeWithoutResult(status -> saveBatch(list));
    }

    private void saveBatch(List<ActivityCanEnrollGradeEntity> list){
        if(!canEnrollGradeManager.saveBatch(list)){
            throw new BusinessException(SystemErrorCode.SYSTEM_ERROR);
        }
    }
    public List<ActivityCanEnrollGradeEntity> buildCanEnrollGrade(List<Long> ids,Long activityId){
        List<ActivityCanEnrollGradeEntity> gradeList=new ArrayList<>();
        ids.forEach((id)-> {
            ActivityCanEnrollGradeEntity grade = new ActivityCanEnrollGradeEntity();
            grade.setId(null);
            grade.setActivityId(activityId);
            grade.setCanEnrollGrade(id);
            grade.setDeletedFlag(false);
            grade.setCreateTime(LocalDateTime.now());
            grade.setUpdateTime(LocalDateTime.now());
            gradeList.add(grade);
        });
        return gradeList;
    }
    //量不大，直接删掉原来的再添加现在的；删除与插入共用同一事务，避免中途失败留下空配置
    public void doUpdateBatchTransaction(List<Long> gradeIds,Long activityId){
        if(Objects.isNull(gradeIds)||gradeIds.isEmpty()){
            return;
        }
        List<ActivityCanEnrollGradeEntity> list = buildCanEnrollGrade(gradeIds,activityId);
        transactionTemplate.executeWithoutResult(status -> {
            deleteBatch(activityId);
            saveBatch(list);
        });
    }

    /**
     * 仅逻辑删除报名年级（事务内调用）
     */
    public void doDeleteBatchTransaction(Long activityId){
        transactionTemplate.executeWithoutResult(status -> deleteBatch(activityId));
    }

    private void deleteBatch(Long activityId){
        LambdaQueryWrapper<ActivityCanEnrollGradeEntity> qw=
                new LambdaQueryWrapper<>();
        qw.select(ActivityCanEnrollGradeEntity::getId)
                .eq(ActivityCanEnrollGradeEntity::getActivityId, activityId)
                .eq(ActivityCanEnrollGradeEntity::getDeletedFlag,false);
        List<ActivityCanEnrollGradeEntity> list = canEnrollGradeManager.list(qw);
        // 空集合调用 updateBatchById 返回 false，会误报系统错误；无配置行本就无需删除
        if(list.isEmpty()){
            return;
        }
        for(ActivityCanEnrollGradeEntity e:list){
            e.setDeletedFlag(true);
        }
        if(!canEnrollGradeManager.updateBatchById(list)){
            throw new BusinessException(SystemErrorCode.SYSTEM_ERROR);
        }
    }

    public PageResult<ActivityCanEnrollGradeVO> queryPage(ActivityCanEnrollGradeQueryForm queryForm) {
        Page<ActivityCanEnrollGradeVO> page = new Page<>(queryForm.getPageNum(), queryForm.getPageSize());
        List<ActivityCanEnrollGradeVO> list = canEnrollGradeManager.getBaseMapper().queryPage(page, queryForm);
        return SmartPageUtil.convert2PageResult(page, list);
    }

    public ResponseDTO<String> add(ActivityCanEnrollGradeAddForm addForm) {
        ActivityCanEnrollGradeEntity entity = SmartBeanUtil.copy(addForm, ActivityCanEnrollGradeEntity.class);
        entity.setDeletedFlag(false);
        canEnrollGradeManager.save(entity);
        return ResponseDTO.ok();
    }

    public ResponseDTO<String> update(ActivityCanEnrollGradeUpdateForm updateForm) {
        ActivityCanEnrollGradeEntity entity = SmartBeanUtil.copy(updateForm, ActivityCanEnrollGradeEntity.class);
        canEnrollGradeManager.updateById(entity);
        return ResponseDTO.ok();
    }

    public ResponseDTO<String> batchDelete(ValidateList<Long> idList) {
        if (CollectionUtils.isEmpty(idList)) {
            return ResponseDTO.ok();
        }
        canEnrollGradeManager.getBaseMapper().batchUpdateDeleted(idList, true);
        return ResponseDTO.ok();
    }

    public ResponseDTO<String> delete(Long id) {
        if (id == null) {
            return ResponseDTO.ok();
        }
        canEnrollGradeManager.getBaseMapper().updateDeleted(id, true);
        return ResponseDTO.ok();
    }
}
