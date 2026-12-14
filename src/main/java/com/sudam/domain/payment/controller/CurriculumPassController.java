package com.sudam.domain.payment.controller;

import com.sudam.domain.payment.dto.response.CurriculumPassResponse;
import com.sudam.domain.payment.exception.code.PaymentSuccessCode;
import com.sudam.domain.payment.service.CurriculumPassService;
import com.sudam.global.ApiResponse;
import com.sudam.global.security.oauth2.CustomOAuth2User;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "결제", description = "계좌이체 + 수담 수동 승인 결제 API")
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/curriculum-passes")
public class CurriculumPassController {

    private final CurriculumPassService curriculumPassService;

    @Operation(summary = "커리큘럼 이용권 연장",
            description = "사용 전 · 만료 전 이용권의 기한을 1개월 늘린다. 한 번만 된다 (1.2.5). 응답의 expiresAt으로 토스트를 만든다.")
    @PostMapping("/{passId}/extensions")
    public ApiResponse<CurriculumPassResponse> extend(
            @AuthenticationPrincipal CustomOAuth2User principal,
            @PathVariable Long passId) {
        return ApiResponse.onSuccess(PaymentSuccessCode.PASS_EXTENDED,
                curriculumPassService.extend(principal.getUserId(), passId));
    }
}
