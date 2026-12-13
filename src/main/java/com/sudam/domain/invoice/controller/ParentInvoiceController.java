package com.sudam.domain.invoice.controller;

import com.sudam.domain.invoice.dto.response.ParentInvoiceResponse;
import com.sudam.domain.invoice.exception.code.InvoiceSuccessCode;
import com.sudam.domain.invoice.service.ParentInvoiceService;
import com.sudam.global.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "학부모 링크", description = "카카오톡 링크로 여는 학부모 화면 API (로그인 없음, 링크 토큰이 열쇠)")
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/links/{token}/invoices")
public class ParentInvoiceController {

    private final ParentInvoiceService parentInvoiceService;

    @Operation(summary = "학부모 교육비 안내 열기",
            description = "교육비 · 정산 단위 · 입금 계좌(전체 번호) · 입금 상태를 돌려주고, 처음 열면 초대 수락으로 처리한다. "
                    + "링크가 없거나 만료 · 폐기됐으면 PARTICIPANT404_1, 그 과외의 청구가 아니거나 취소됐으면 INVOICE404_1.")
    @GetMapping("/{invoiceId}")
    public ApiResponse<ParentInvoiceResponse> get(@PathVariable String token, @PathVariable Long invoiceId) {
        return ApiResponse.onSuccess(InvoiceSuccessCode.PARENT_INVOICE_FOUND, parentInvoiceService.get(token, invoiceId));
    }

    @Operation(summary = "학부모 [입금했어요]",
            description = "입금 대기 · 일부 입금 청구를 확인 대기(CONFIRM_REQUESTED)로 바꾸고 누른 학부모 · 시각을 남긴다. "
                    + "선생님 입금 현황에 '학부모님이 [입금했어요]를 눌렀어요'로 보인다. "
                    + "다른 상태(이미 확인 대기 · 입금 완료)면 INVOICE409_5.")
    @PostMapping("/{invoiceId}/confirm-requests")
    public ApiResponse<ParentInvoiceResponse> requestConfirm(@PathVariable String token,
                                                             @PathVariable Long invoiceId) {
        return ApiResponse.onSuccess(InvoiceSuccessCode.PARENT_CONFIRM_REQUESTED,
                parentInvoiceService.requestConfirm(token, invoiceId));
    }
}
