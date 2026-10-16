package com.akkkka.module.support.pay.controller;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.akkkka.common.domain.PageResult;
import com.akkkka.common.domain.ResponseDTO;
import com.akkkka.module.support.pay.domain.form.LedgerVoucherQueryForm;
import com.akkkka.module.support.pay.domain.vo.LedgerAccountSummaryVO;
import com.akkkka.module.support.pay.domain.vo.LedgerVoucherDetailVO;
import com.akkkka.module.support.pay.domain.vo.LedgerVoucherVO;
import com.akkkka.module.support.pay.service.LedgerService;

import cn.dev33.satoken.annotation.SaCheckPermission;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;

/**
 * 账务查询 Controller（管理端）
 * <p>
 * 请求路径包含 backend 段：由 AdminInterceptor 解析为管理端登录用户；
 * 只读接口：账户试算平衡 + 凭证流水 + 凭证借贷分录明细
 *
 * @Author akkkka114514
 * @Date 2026-10-16
 * @Copyright akkkka114514
 */

@RestController
@Tag(name = "账务查询（管理端）")
@RequestMapping("backend")
public class LedgerAdminController {

    @Resource
    private LedgerService ledgerService;

    @Operation(summary = "记账账户列表+试算平衡（资产合计==负债合计） @author akkkka114514")
    @GetMapping("/ledger/accountSummary")
    @SaCheckPermission("ledger:query")
    public ResponseDTO<LedgerAccountSummaryVO> accountSummary() {
        return ResponseDTO.ok(ledgerService.queryAccountSummary());
    }

    @Operation(summary = "记账凭证分页查询（管理端） @author akkkka114514")
    @PostMapping("/ledger/voucherQueryPage")
    @SaCheckPermission("ledger:query")
    public ResponseDTO<PageResult<LedgerVoucherVO>> voucherQueryPage(@RequestBody @Valid LedgerVoucherQueryForm queryForm) {
        return ResponseDTO.ok(ledgerService.queryVoucherPage(queryForm));
    }

    @Operation(summary = "记账凭证详情（凭证头+借贷分录） @author akkkka114514")
    @GetMapping("/ledger/voucherDetail")
    @SaCheckPermission("ledger:query")
    public ResponseDTO<LedgerVoucherDetailVO> voucherDetail(@RequestParam Long voucherId) {
        return ResponseDTO.ok(ledgerService.voucherDetail(voucherId));
    }
}
