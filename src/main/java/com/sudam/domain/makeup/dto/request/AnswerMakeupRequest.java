package com.sudam.domain.makeup.dto.request;

import com.sudam.domain.makeup.enums.MakeupChoice;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

public record AnswerMakeupRequest(

        @NotNull(message = "답변을 골라 주세요.")
        MakeupChoice choice,

        // CANDIDATE일 때만 쓴다. OTHER_DATE면 보내도 무시한다.
        @Min(value = 0, message = "후보 순번은 0~2입니다.")
        @Max(value = 2, message = "후보 순번은 0~2입니다.")
        Integer candidateIndex
) {

    @AssertTrue(message = "고른 후보(candidateIndex)를 함께 보내 주세요.")
    public boolean isCandidateIndexPresent() {
        return choice != MakeupChoice.CANDIDATE || candidateIndex != null;
    }
}
