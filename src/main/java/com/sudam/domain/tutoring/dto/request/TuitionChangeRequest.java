package com.sudam.domain.tutoring.dto.request;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

/**
 * 수업료 바꾸기 시트 '새 수업료 (N회)' (2.5.1). 과외 만들기와 같은 범위다.
 */
public record TuitionChangeRequest(

        @NotNull(message = "새 수업료를 입력해 주세요.")
        @Min(value = 10_000, message = "수업료는 10,000원 이상이어야 해요.")
        @Max(value = 10_000_000, message = "수업료는 10,000,000원 이하여야 해요.")
        Integer tuitionFee
) {
}
