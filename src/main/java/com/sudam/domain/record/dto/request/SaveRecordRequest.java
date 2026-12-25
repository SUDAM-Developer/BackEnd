package com.sudam.domain.record.dto.request;

import com.sudam.domain.record.enums.HomeworkResult;
import com.sudam.domain.record.enums.Understanding;
import com.sudam.domain.session.service.LessonRef;
import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;
import java.util.List;
import java.util.Objects;

public record SaveRecordRequest(

        // 저장된 예정 회차 (보강 · 시간 변경)
        Long sessionId,

        // 저장 전 정규 회차.
        Long scheduleId,
        LocalDate originalDate,

        // 실제 수업한 날짜. 회차 참조 없이 이것만 보내면 추가 회차다.
        LocalDate recordDate,

        @Size(max = 5, message = "교재는 5개까지 기록할 수 있습니다.")
        List<@Valid ProgressRequest> progress, // 교재별 진도. [안 함] 교재는 빼고 보낸다. 비거나 없으면 진도 없이 저장

        @NotNull(message = "이해도를 선택해 주세요.")
        Understanding understanding,

        HomeworkResult previousHomeworkResult,

        @Size(max = 100, message = "다음 숙제는 100자 이내로 입력해 주세요.")
        String nextHomework,

        @Size(max = 100, message = "관찰 메모는 100자 이내로 입력해 주세요.")
        String observationMemo
) {

    // progress를 빼고 보내도(null) 서비스가 빈 목록으로 다루도록 맞춘다.
    public SaveRecordRequest {
        progress = progress == null ? List.of() : progress;
    }

    public record ProgressRequest(

            @NotNull(message = "교재를 선택해 주세요.")
            Long textbookId,

            @NotNull(message = "시작 진도를 입력해 주세요.")
            @Min(value = 0, message = "진도는 0 이상이어야 합니다.")
            Integer startPosition,

            @NotNull(message = "끝 진도를 입력해 주세요.")
            @Min(value = 0, message = "진도는 0 이상이어야 합니다.")
            Integer endPosition
    ) {
    }

    // LessonRef 생성자가 던지기 전에 400으로 막는다. 결과 키는 lessonRef다.
    @AssertTrue(message = "sessionId · (scheduleId, originalDate) · recordDate 중 하나만 보내 주세요.")
    public boolean isLessonRef() {
        return isExtra() || LessonRef.isValid(sessionId, scheduleId, originalDate);
    }

    public boolean isExtra() {
        return sessionId == null && scheduleId == null && originalDate == null && recordDate != null;
    }

    public LessonRef toLessonRef() {
        return new LessonRef(sessionId, scheduleId, originalDate);
    }

    // 같은 교재가 두 줄이면 session_progress 유니크 제약에서 500이 나기 전에 400으로 막는다.
    @AssertTrue(message = "같은 교재를 두 번 입력할 수 없습니다.")
    public boolean isTextbookIdsUnique() {
        if (progress == null) {
            return true;
        }
        return progress.stream()
                .filter(Objects::nonNull)
                .map(ProgressRequest::textbookId)
                .distinct()
                .count() == progress.size();
    }
}
