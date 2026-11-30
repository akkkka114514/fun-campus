package com.akkkka.admin.module.system.notice.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import cn.hutool.extra.servlet.JakartaServletUtil;
import com.akkkka.admin.module.system.notice.domain.form.NoticeAddForm;
import com.akkkka.admin.module.system.notice.domain.form.NoticeBackendUserQueryForm;
import com.akkkka.admin.module.system.notice.domain.form.NoticeQueryForm;
import com.akkkka.admin.module.system.notice.domain.form.NoticeUpdateForm;
import com.akkkka.admin.module.system.notice.domain.form.NoticeViewRecordQueryForm;
import com.akkkka.admin.module.system.notice.domain.vo.NoticeBackendUserVO;
import com.akkkka.admin.module.system.notice.domain.vo.NoticeDetailVO;
import com.akkkka.admin.module.system.notice.domain.vo.NoticeTypeVO;
import com.akkkka.admin.module.system.notice.domain.vo.NoticeUpdateFormVO;
import com.akkkka.admin.module.system.notice.domain.vo.NoticeVO;
import com.akkkka.admin.module.system.notice.domain.vo.NoticeViewRecordVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import com.akkkka.admin.constant.AdminSwaggerTagConst;
import com.akkkka.admin.module.system.notice.service.NoticeBackendUserService;
import com.akkkka.admin.module.system.notice.service.NoticeService;
import com.akkkka.admin.module.system.notice.service.NoticeTypeService;
import com.akkkka.common.domain.PageResult;
import com.akkkka.common.domain.ResponseDTO;
import com.akkkka.common.util.SmartRequestUtil;
import com.akkkka.module.support.operatelog.annotation.OperateLog;
import com.akkkka.module.support.repeatsubmit.annoation.RepeatSubmit;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 公告、通知、新闻等等
 *
 * @Author 1024创新实验室-主任: 卓大
 * @Date 2022-08-12 21:40:39
 * @Wechat 卓大1024
 * @Email lab1024@163.com
 * @Copyright <a href="https://1024lab.net">1024创新实验室</a>
 */
@Tag(name = AdminSwaggerTagConst.System.SYSTEM_NOTICE)
@RestController
@OperateLog
@RequestMapping("backend")
public class NoticeController {

    @Resource
    private NoticeService noticeService;

    @Resource
    private NoticeTypeService noticeTypeService;

    @Resource
    private NoticeBackendUserService noticeBackendUserService;

    // --------------------- 通知公告类型 -------------------------

    @Operation(summary = "通知公告类型-获取全部 @author 卓大")
    @GetMapping("/noticeType/getAll")
    public ResponseDTO<List<NoticeTypeVO>> getAll() {
        return ResponseDTO.ok(noticeTypeService.getAll());
    }

    @Operation(summary = "通知公告类型-添加 @author 卓大")
    @GetMapping("/noticeType/add/{name}")
    public ResponseDTO<String> add(@PathVariable String name) {
        return noticeTypeService.add(name);
    }

    @Operation(summary = "通知公告类型-修改 @author 卓大")
    @GetMapping("/noticeType/update/{noticeTypeId}/{name}")
    public ResponseDTO<String> update(@PathVariable Long noticeTypeId, @PathVariable String name) {
        return noticeTypeService.update(noticeTypeId, name);
    }

    @Operation(summary = "通知公告类型-删除 @author 卓大")
    @GetMapping("/noticeType/delete/{noticeTypeId}")
    public ResponseDTO<String> deleteNoticeType(@PathVariable Long noticeTypeId) {
        return noticeTypeService.delete(noticeTypeId);
    }

    // --------------------- 【管理】通知公告-------------------------


    @Operation(summary = "【管理】通知公告-分页查询 @author 卓大")
    @PostMapping("/notice/query")
    @SaCheckPermission("oa:notice:query")
    public ResponseDTO<PageResult<NoticeVO>> query(@RequestBody @Valid NoticeQueryForm queryForm) {
        return ResponseDTO.ok(noticeService.query(queryForm));
    }

    @Operation(summary = "【管理】通知公告-添加 @author 卓大")
    @PostMapping("/notice/add")
    @RepeatSubmit
    @SaCheckPermission("oa:notice:add")
    public ResponseDTO<String> add(@RequestBody @Valid NoticeAddForm addForm) {
        addForm.setCreateUserId(SmartRequestUtil.getRequestUserId());
        return noticeService.add(addForm);
    }

    @Operation(summary = "【管理】通知公告-更新 @author 卓大")
    @PostMapping("/notice/update")
    @RepeatSubmit
    @SaCheckPermission("oa:notice:update")
    public ResponseDTO<String> update(@RequestBody @Valid NoticeUpdateForm updateForm) {
        return noticeService.update(updateForm);
    }

    @Operation(summary = "【管理】通知公告-更新详情 @author 卓大")
    @GetMapping("/notice/getUpdateVO/{noticeId}")
    @SaCheckPermission("oa:notice:update")
    public ResponseDTO<NoticeUpdateFormVO> getUpdateFormVO(@PathVariable Long noticeId) {
        return ResponseDTO.ok(noticeService.getUpdateFormVO(noticeId));
    }

    @Operation(summary = "【管理】通知公告-删除 @author 卓大")
    @GetMapping("/notice/delete/{noticeId}")
    @SaCheckPermission("oa:notice:delete")
    public ResponseDTO<String> delete(@PathVariable Long noticeId) {
        return noticeService.delete(noticeId);
    }

    // --------------------- 【后台用户】查看 通知公告 -------------------------


    @Operation(summary = "【后台用户】通知公告-查看详情 @author 卓大")
    @GetMapping("/notice/backend-user/view/{noticeId}")
    public ResponseDTO<NoticeDetailVO> view(@PathVariable Long noticeId, HttpServletRequest request) {
        return noticeBackendUserService.view(
                SmartRequestUtil.getRequestUserId(),
                noticeId,
                JakartaServletUtil.getClientIP(request),
                request.getHeader("User-Agent")
        );
    }

    @Operation(summary = "【后台用户】通知公告-查询全部 @author 卓大")
    @PostMapping("/notice/backend-user/query")
    public ResponseDTO<PageResult<NoticeBackendUserVO>> queryBackendUserNotice(@RequestBody @Valid NoticeBackendUserQueryForm noticeBackendUserQueryForm) {
        return noticeBackendUserService.queryList(SmartRequestUtil.getRequestUserId(), noticeBackendUserQueryForm);
    }

    @Operation(summary = "【后台用户】通知公告-查询 查看记录 @author 卓大")
    @PostMapping("/notice/backend-user/queryViewRecord")
    public ResponseDTO<PageResult<NoticeViewRecordVO>> queryViewRecord(@RequestBody @Valid NoticeViewRecordQueryForm noticeViewRecordQueryForm) {
        return ResponseDTO.ok(noticeBackendUserService.queryViewRecord(noticeViewRecordQueryForm));
    }
}