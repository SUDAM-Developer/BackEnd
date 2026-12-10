package com.sudam.domain.session.dto.request;

import com.sudam.domain.session.enums.CancelReason;
import com.sudam.domain.session.service.LessonRef;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotNull;

import java.time.LocalDate;

public record CancelSessionRequest(

        // 저장된 회차 (보강 · 시간 변경)
        Long sessionId,

        // 저장 전 정규 회차
        Long scheduleId,
        LocalDate originalDate,

        @NotNull(message = "휴강 사유를 선택해 주세요.")
        CancelReason cancelReason
) {

    // LessonRef 생성자가 던지기 전에 400으로 막는다. 결과 키는 lessonRef다.
    @AssertTrue(message = "sessionId 또는 (scheduleId, originalDate) 중 하나만 보내 주세요.")
    public boolean isLessonRef() {
        boolean bySession = sessionId != null && scheduleId == null && originalDate == null;
        boolean bySchedule = sessionId == null && scheduleId != null && originalDate != null;
        return bySession || bySchedule;
    }

    public LessonRef toLessonRef() {
        return new LessonRef(sessionId, scheduleId, originalDate);
    }
}
