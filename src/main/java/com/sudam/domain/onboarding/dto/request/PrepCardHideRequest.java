package com.sudam.domain.onboarding.dto.request;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotNull;

/**
 * 첫 과외 준비 카드 ✕ (11.1.1). 다시 보이기는 없어서 true만 받는다.
 */
public record PrepCardHideRequest(

        @NotNull(message = "cardHidden을 보내 주세요.")
        @AssertTrue(message = "카드는 숨기기(true)만 할 수 있어요.")
        Boolean cardHidden
) {
}
