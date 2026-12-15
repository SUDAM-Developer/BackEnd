package com.sudam.domain.payment.controller;

import com.sudam.domain.payment.dto.request.CreatePaymentRequest;
import com.sudam.domain.payment.dto.response.CheckoutResponse;
import com.sudam.domain.payment.dto.response.PaymentRequestResponse;
import com.sudam.domain.payment.enums.PaymentProduct;
import com.sudam.domain.payment.exception.code.PaymentSuccessCode;
import com.sudam.domain.payment.service.PaymentRequestResult;
import com.sudam.domain.payment.service.PaymentRequestService;
import com.sudam.global.ApiResponse;
import com.sudam.global.security.oauth2.CustomOAuth2User;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@Tag(name = "결제", description = "계좌이체 + 수담 수동 승인 결제 API")
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/payment-requests")
public class PaymentRequestController {

    private final PaymentRequestService paymentRequestService;

    @Operation(summary = "결제 · 입금 안내",
            description = "결제 화면(T-31) · 구독 시트(T-33)에 보여 줄 금액 · 수담 입금 계좌 · 입금자명. "
                    + "같은 상품이 이미 승인 대기면 pendingRequestId가 있으니 입금 확인 화면(T-32)으로 바로 간다.")
    @GetMapping("/checkout")
    public ApiResponse<CheckoutResponse> checkout(
            @AuthenticationPrincipal CustomOAuth2User principal,
            @RequestParam PaymentProduct product) {
        return ApiResponse.onSuccess(PaymentSuccessCode.CHECKOUT_FOUND,
                paymentRequestService.checkout(principal.getUserId(), product));
    }

    @Operation(summary = "입금했어요",
            description = "승인 대기 결제 요청을 만든다. 아무것도 바로 열리지 않고 관리자가 승인해야 열린다. "
                    + "같은 상품이 이미 승인 대기면 새로 만들지 않고 그 요청을 200(PAYMENT200_2)으로 돌려준다.")
    @PostMapping
    public ResponseEntity<ApiResponse<PaymentRequestResponse>> request(
            @AuthenticationPrincipal CustomOAuth2User principal,
            @Valid @RequestBody CreatePaymentRequest request) {
        PaymentRequestResult result = paymentRequestService.request(principal.getUserId(), request.product(), null,
                request.consultStudentId());
        PaymentSuccessCode code = result.created()
                ? PaymentSuccessCode.PAYMENT_REQUESTED
                : PaymentSuccessCode.PAYMENT_ALREADY_REQUESTED;
        return ResponseEntity
                .status(code.getStatus())
                .body(ApiResponse.onSuccess(code, result.response()));
    }

    @Operation(summary = "입금 확인 (결제 요청 상태)", description = "입금 확인 화면(T-32)의 승인 대기 · 승인 · 확인 못 함 상태.")
    @GetMapping("/{paymentRequestId}")
    public ApiResponse<PaymentRequestResponse> get(
            @AuthenticationPrincipal CustomOAuth2User principal,
            @PathVariable Long paymentRequestId) {
        return ApiResponse.onSuccess(PaymentSuccessCode.PAYMENT_REQUEST_FOUND,
                paymentRequestService.get(principal.getUserId(), paymentRequestId));
    }

    @Operation(summary = "입금 내역", description = "설정 '결제 · 이용권'의 입금 내역. 최신순.")
    @GetMapping
    public ApiResponse<List<PaymentRequestResponse>> list(@AuthenticationPrincipal CustomOAuth2User principal) {
        return ApiResponse.onSuccess(PaymentSuccessCode.PAYMENT_REQUESTS_FOUND,
                paymentRequestService.list(principal.getUserId()));
    }
}
