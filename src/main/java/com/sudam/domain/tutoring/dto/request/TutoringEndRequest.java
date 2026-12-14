package com.sudam.domain.tutoring.dto.request;

import jakarta.validation.constraints.NotNull;

/**
 * 수업 종료 시트 (7.1.2). [마지막 리포트와 함께 종료] = true, [리포트 없이 종료] = false. 인정 회차가 0이면 무시한다.
 */
public record TutoringEndRequest(

        @NotNull(message = "마지막 리포트를 만들지 골라 주세요.")
        Boolean createFinalReport
) {
}
