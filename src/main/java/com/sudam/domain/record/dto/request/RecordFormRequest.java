package com.sudam.domain.record.dto.request;

import com.sudam.domain.session.service.LessonRef;
import jakarta.validation.constraints.AssertTrue;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDate;

// 기록 화면 조회의 쿼리 파라미터.
public record RecordFormRequest(

        // 저장된 예정 회차 (보강 · 시간 변경)
        Long sessionId,

        // 저장 전 정규 회차
        Long scheduleId,
        @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate originalDate
) {

    // LessonRef 생성자가 던지기 전에 400으로 막는다. 결과 키는 lessonRef다.
    @AssertTrue(message = "sessionId 또는 (scheduleId, originalDate) 중 하나만 보내 주세요.")
    public boolean isLessonRef() {
        return LessonRef.isValid(sessionId, scheduleId, originalDate);
    }

    public LessonRef toLessonRef() {
        return new LessonRef(sessionId, scheduleId, originalDate);
    }
}
