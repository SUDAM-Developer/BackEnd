package com.sudam.domain.intro.dto.request;

import com.sudam.domain.intro.enums.IntroLengthMode;
import jakarta.validation.constraints.NotNull;

/**
 * 길이 칩: 짧게 · 핵심 5칸 / 보통 · 8칸 모두 (11.2.4).
 */
public record IntroLengthRequest(

        @NotNull(message = "길이를 골라 주세요.")
        IntroLengthMode lengthMode
) {
}
