package com.sudam.domain.onboarding.controller;

import com.sudam.domain.onboarding.dto.request.OnboardingStageRequest;
import com.sudam.domain.onboarding.dto.request.PrepCardHideRequest;
import com.sudam.domain.onboarding.dto.response.OnboardingResponse;
import com.sudam.domain.onboarding.exception.code.OnboardingSuccessCode;
import com.sudam.domain.onboarding.service.OnboardingService;
import com.sudam.domain.user.exception.code.UserSuccessCode;
import com.sudam.global.ApiResponse;
import com.sudam.global.security.oauth2.CustomOAuth2User;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "온보딩", description = "가입 단계 선택 · 첫 과외 준비(준비 카드 · 탭 잠금) API")
@RestController
@RequiredArgsConstructor
public class OnboardingController {

    private final OnboardingService onboardingService;

    @Operation(summary = "가입 단계 선택",
            description = "T-23 '지금 어떤 단계인가요?' [시작하기]. PREPARING(첫 과외 준비) / TEACHING(이미 과외 중). "
                    + "응답은 GET /onboarding과 같다. 프로필이 없으면 USER404_2.")
    @PutMapping("/api/v1/users/me/onboarding-stage")
    public ApiResponse<OnboardingResponse> chooseStage(@AuthenticationPrincipal CustomOAuth2User principal,
                                                       @Valid @RequestBody OnboardingStageRequest request) {
        return ApiResponse.onSuccess(UserSuccessCode.STAGE_CHOSEN,
                onboardingService.chooseStage(principal.getUserId(), request.stage()));
    }

    @Operation(summary = "첫 과외 준비 상태",
            description = "앱을 열 때 · 홈에 올 때 부른다. tabsLocked면 준비 중 홈(T-29) + 탭 잠금. "
                    + "card는 첫 과외 준비 카드(n/4), introCard는 소개서 진단 카드, pass는 쓸 수 있는 이용권.")
    @GetMapping("/api/v1/onboarding")
    public ApiResponse<OnboardingResponse> get(@AuthenticationPrincipal CustomOAuth2User principal) {
        return ApiResponse.onSuccess(OnboardingSuccessCode.ONBOARDING_FOUND,
                onboardingService.get(principal.getUserId()));
    }

    @Operation(summary = "첫 과외 준비 카드 숨기기",
            description = "4/4를 마친 카드의 ✕. 네 단계 전이면 ONBOARDING409_1. 다시 보이기는 없다.")
    @PatchMapping("/api/v1/onboarding")
    public ApiResponse<OnboardingResponse> hide(@AuthenticationPrincipal CustomOAuth2User principal,
                                                @Valid @RequestBody PrepCardHideRequest request) {
        return ApiResponse.onSuccess(OnboardingSuccessCode.PREP_CARD_HIDDEN,
                onboardingService.hidePrepCard(principal.getUserId()));
    }
}
