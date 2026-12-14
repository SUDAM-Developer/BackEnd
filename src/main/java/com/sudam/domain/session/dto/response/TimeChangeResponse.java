package com.sudam.domain.session.dto.response;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.sudam.domain.session.entity.SessionTimeChange;
import com.sudam.domain.session.enums.TimeChangeStatus;

import java.time.LocalDate;
import java.time.LocalTime;

/**
 * 수업 시간 바꾸기 요청 · 반영 결과.
 *
 * @param timeChangeId 카톡 공유(POST /shares, kind TIME_CHANGE)의 sourceId, 반영 API의 경로 값
 * @param sessionId    반영해서 생긴(또는 바뀐) 회차. 요청 단계에서 저장 전 정규 회차면 null
 */
public record TimeChangeResponse(
        Long timeChangeId,
        Long sessionId,
        LocalDate date,
        @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "HH:mm") LocalTime beforeStartTime,
        @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "HH:mm") LocalTime beforeEndTime,
        @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "HH:mm") LocalTime afterStartTime,
        @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "HH:mm") LocalTime afterEndTime,
        TimeChangeStatus status
) {

    public static TimeChangeResponse from(SessionTimeChange change) {
        return new TimeChangeResponse(change.getId(),
                change.getSession() == null ? null : change.getSession().getId(),
                change.getTargetDate(), change.getBeforeStartTime(), change.getBeforeEndTime(),
                change.getAfterStartTime(), change.getAfterEndTime(), change.getStatus());
    }
}
