package com.akkkka.module.support.pay.controller;

import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.akkkka.common.domain.PageResult;
import com.akkkka.common.domain.ResponseDTO;
import com.akkkka.module.support.pay.constant.PayoutRunTypeEnum;
import com.akkkka.module.support.pay.domain.form.PayoutQueryForm;
import com.akkkka.module.support.pay.domain.form.PayoutRunForm;
import com.akkkka.module.support.pay.domain.vo.PayoutBalanceVO;
import com.akkkka.module.support.pay.domain.vo.PayoutVO;
import com.akkkka.module.support.pay.service.PayoutService;
import com.akkkka.module.support.repeatsubmit.annoation.RepeatSubmit;

import cn.dev33.satoken.annotation.SaCheckPermission;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;

/**
 * 打款管理 Controller（管理端）
 * <p>
 * 请求路径包含 backend 段：由 AdminInterceptor 解析为管理端登录用户；
 * 手动打款为定时结算外的兜底入口（补打/提前结算），金额不填默认全额；
 * 打款结果以渠道异步回调为准，成功后自动记账（借主体待结算/贷渠道在途）
 *
 * @Author akkkka114514
 * @Date 2026-10-16
 * @Copyright akkkka114514
 */

@RestController
@Tag(name = "打款管理（管理端）")
@RequestMapping("backend")
public class PayoutAdminController {

    @Resource
    private PayoutService payoutService;

    @Operation(summary = "手动发起打款（金额不填=按可结算余额全额打款） @author akkkka114514")
    @PostMapping("/payout/run")
    @SaCheckPermission("payout:run")
    @RepeatSubmit(intervalMilliSecond = 5 * 1000)
    public ResponseDTO<PayoutVO> run(@RequestBody @Valid PayoutRunForm runForm) {
        return ResponseDTO.ok(payoutService.runPayout(runForm.getPayeeAccountNo(), runForm.getAmountFen(),
                PayoutRunTypeEnum.MANUAL));
    }

    @Operation(summary = "打款单分页查询（管理端） @author akkkka114514")
    @PostMapping("/payout/queryPage")
    @SaCheckPermission("payout:query")
    public ResponseDTO<PageResult<PayoutVO>> queryPage(@RequestBody @Valid PayoutQueryForm queryForm) {
        return ResponseDTO.ok(payoutService.queryPayoutPage(queryForm));
    }

    @Operation(summary = "各主体可结算余额列表（发起打款弹窗：选主体 + 展示可打款上限） @author akkkka114514")
    @GetMapping("/payout/payeeBalanceList")
    @SaCheckPermission("payout:query")
    public ResponseDTO<List<PayoutBalanceVO>> payeeBalanceList() {
        return ResponseDTO.ok(payoutService.queryPayeeBalanceList());
    }
}
