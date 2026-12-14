package com.sudam.domain.session.dto.request;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.sudam.domain.session.service.LessonRef;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotNull;

import java.time.LocalDate;
import java.time.LocalTime;

/**
 * 수업 시간 바꾸기 (5.2.4). 회차는 저장된 회차면 sessionId, 저장 전 정규 회차면 (scheduleId, originalDate)로 고른다.
 */
public record TimeChangeRequest(

        // 저장된 회차 (보강 · 이미 시간을 바꾼 회차)
        Long sessionId,

        // 저장 전 정규 회차
        Long scheduleId,
        LocalDate originalDate,

        @NotNull(message = "바꿀 시각을 골라 주세요.")
        @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "HH:mm")
        LocalTime startTime
) {

    @AssertTrue(message = "sessionId 또는 (scheduleId, originalDate) 중 하나만 보내 주세요.")
    public boolean isLessonRef() {
        return LessonRef.isValid(sessionId, scheduleId, originalDate);
    }

    public LessonRef toLessonRef() {
        return new LessonRef(sessionId, scheduleId, originalDate);
    }
}
