package com.sudam.domain.onboarding.dto.request;

import com.sudam.domain.user.enums.OnboardingStage;
import jakarta.validation.constraints.NotNull;

/**
 * 가입 마지막 단계 선택 (T-23 '지금 어떤 단계인가요?').
 */
public record OnboardingStageRequest(

        @NotNull(message = "단계를 골라 주세요.")
        OnboardingStage stage
) {
}
