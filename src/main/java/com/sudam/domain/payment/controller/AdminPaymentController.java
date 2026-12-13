package com.sudam.domain.payment.controller;

import com.sudam.domain.payment.dto.request.RejectPaymentRequest;
import com.sudam.domain.payment.dto.response.AdminPaymentRequestPageResponse;
import com.sudam.domain.payment.dto.response.AdminPaymentRequestResponse;
import com.sudam.domain.payment.enums.PaymentRequestStatus;
import com.sudam.domain.payment.exception.code.PaymentSuccessCode;
import com.sudam.domain.payment.service.AdminPaymentService;
import com.sudam.global.ApiResponse;
import com.sudam.global.security.oauth2.CustomOAuth2User;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "관리자 입금 승인", description = "수담 운영자(users.is_admin) 전용. 통장을 확인하고 결제 요청을 승인 · 반려한다 (11.5.4)")
// 쿼리 파라미터 제약(@Min · @Max)은 MVC 내장 메서드 검증이 처리한다 (HandlerMethodValidationException → COMMON400).
// 클래스에 @Validated를 붙이면 AOP 검증이 먼저 가로채 ConstraintViolationException(500)이 되므로 붙이지 않는다.
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/admin/payment-requests")
public class AdminPaymentController {

    private final AdminPaymentService adminPaymentService;

    @Operation(summary = "결제 요청 목록", description = "승인 대기 먼저 오래된 순, 처리된 요청은 최근 처리 순. status로 거를 수 있다.")
    @GetMapping
    public ApiResponse<AdminPaymentRequestPageResponse> list(
            @AuthenticationPrincipal CustomOAuth2User principal,
            @RequestParam(required = false) PaymentRequestStatus status,
            @RequestParam(defaultValue = "0") @Min(value = 0, message = "page는 0 이상이어야 합니다.") int page,
            @RequestParam(defaultValue = "20") @Min(value = 1, message = "size는 1 이상이어야 합니다.")
            @Max(value = 100, message = "size는 100 이하여야 합니다.") int size) {
        return ApiResponse.onSuccess(PaymentSuccessCode.ADMIN_PAYMENT_REQUESTS_FOUND,
                adminPaymentService.list(principal.getUserId(), status, page, size));
    }

    @Operation(summary = "승인",
            description = "묶음 = 소개서 전문 열기 + 이용권 1개, 이용권 = 이용권 1개, 구독 = 시작 또는 결제일 연장. "
                    + "승인 대기일 때만 처리되고 두 번째 승인은 PAYMENT409_1.")
    @PostMapping("/{paymentRequestId}/approval")
    public ApiResponse<AdminPaymentRequestResponse> approve(
            @AuthenticationPrincipal CustomOAuth2User principal,
            @PathVariable Long paymentRequestId) {
        return ApiResponse.onSuccess(PaymentSuccessCode.PAYMENT_APPROVED,
                adminPaymentService.approve(principal.getUserId(), paymentRequestId));
    }

    @Operation(summary = "반려", description = "'확인 못 함'으로 바꾼다. 사유는 선택. 선생님은 다시 [입금했어요]로 새 요청을 만든다.")
    @PostMapping("/{paymentRequestId}/rejection")
    public ApiResponse<AdminPaymentRequestResponse> reject(
            @AuthenticationPrincipal CustomOAuth2User principal,
            @PathVariable Long paymentRequestId,
            @Valid @RequestBody(required = false) RejectPaymentRequest request) {
        RejectPaymentRequest body = request != null ? request : RejectPaymentRequest.empty();
        return ApiResponse.onSuccess(PaymentSuccessCode.PAYMENT_REJECTED,
                adminPaymentService.reject(principal.getUserId(), paymentRequestId, body.reason()));
    }
}
