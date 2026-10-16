package com.akkkka.module.support.pay.controller;

import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.akkkka.common.domain.PageResult;
import com.akkkka.common.domain.ResponseDTO;
import com.akkkka.common.util.SmartRequestUtil;
import com.akkkka.module.support.pay.domain.form.ReconBatchQueryForm;
import com.akkkka.module.support.pay.domain.form.ReconDiffHandleForm;
import com.akkkka.module.support.pay.domain.form.ReconDiffQueryForm;
import com.akkkka.module.support.pay.domain.form.ReconRunForm;
import com.akkkka.module.support.pay.domain.vo.ReconBatchVO;
import com.akkkka.module.support.pay.domain.vo.ReconDiffVO;
import com.akkkka.module.support.pay.domain.vo.ReconRunResultVO;
import com.akkkka.module.support.pay.service.ReconService;
import com.akkkka.module.support.repeatsubmit.annoation.RepeatSubmit;

import cn.dev33.satoken.annotation.SaCheckPermission;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;

/**
 * 对账管理 Controller（管理端）
 * <p>
 * 请求路径包含 backend 段：由 AdminInterceptor 解析为管理端登录用户；
 * 手动对账支持指定日期补对（定时任务外的兜底入口），差异处理带操作人留痕
 *
 * @Author akkkka114514
 * @Date 2026-10-16
 * @Copyright akkkka114514
 */

@RestController
@Tag(name = "对账管理（管理端）")
@RequestMapping("backend")
public class ReconAdminController {

    @Resource
    private ReconService reconService;

    @Operation(summary = "手动对账（指定日期补对，不允许晚于今天） @author akkkka114514")
    @PostMapping("/recon/runManual")
    @SaCheckPermission("recon:run")
    @RepeatSubmit(intervalMilliSecond = 5 * 1000)
    public ResponseDTO<ReconRunResultVO> runManual(@RequestBody @Valid ReconRunForm runForm) {
        return ResponseDTO.ok(reconService.runManual(runForm.getBillDate()));
    }

    @Operation(summary = "对账批次分页查询（管理端） @author akkkka114514")
    @PostMapping("/recon/batchQueryPage")
    @SaCheckPermission("recon:query")
    public ResponseDTO<PageResult<ReconBatchVO>> batchQueryPage(@RequestBody @Valid ReconBatchQueryForm queryForm) {
        return ResponseDTO.ok(reconService.queryBatchPage(queryForm));
    }

    @Operation(summary = "对账差异分页查询（按批次） @author akkkka114514")
    @PostMapping("/recon/diffQueryPage")
    @SaCheckPermission("recon:query")
    public ResponseDTO<PageResult<ReconDiffVO>> diffQueryPage(@RequestBody @Valid ReconDiffQueryForm queryForm) {
        return ResponseDTO.ok(reconService.queryDiffPage(queryForm));
    }

    @Operation(summary = "对账差异处理（已处理/已忽略+备注留痕） @author akkkka114514")
    @PostMapping("/recon/handleDiff")
    @SaCheckPermission("recon:handle")
    @RepeatSubmit(intervalMilliSecond = 3 * 1000)
    public ResponseDTO<String> handleDiff(@RequestBody @Valid ReconDiffHandleForm handleForm) {
        reconService.handleDiff(handleForm, SmartRequestUtil.getRequestUserId());
        return ResponseDTO.ok();
    }
}
