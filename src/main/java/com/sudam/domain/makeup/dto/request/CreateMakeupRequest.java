package com.sudam.domain.makeup.dto.request;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.sudam.domain.session.service.LessonRef;
import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

public record CreateMakeupRequest(

        // 저장된 회차 (보강 · 시간 변경, 또는 이미 휴강한 미인정 회차)
        Long sessionId,

        // 저장 전 정규 회차
        Long scheduleId,
        LocalDate originalDate,

        @NotNull(message = "보강 후보를 골라 주세요.")
        @Size(min = 1, max = 3, message = "보강 후보는 1~3개 골라 주세요.")
        List<@Valid @NotNull(message = "보강 후보를 골라 주세요.") CandidateRequest> candidates
) {

    public record CandidateRequest(

            @NotNull(message = "후보 날짜를 골라 주세요.")
            LocalDate date,

            @NotNull(message = "후보 시각을 골라 주세요.")
            @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "HH:mm")
            LocalTime startTime
    ) {
    }

    @AssertTrue(message = "sessionId 또는 (scheduleId, originalDate) 중 하나만 보내 주세요.")
    public boolean isLessonRef() {
        return LessonRef.isValid(sessionId, scheduleId, originalDate);
    }

    public LessonRef toLessonRef() {
        return new LessonRef(sessionId, scheduleId, originalDate);
    }
}
