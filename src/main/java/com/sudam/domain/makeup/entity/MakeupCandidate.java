package com.sudam.domain.makeup.entity;

import com.fasterxml.jackson.annotation.JsonFormat;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;

public record MakeupCandidate(
        @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "yyyy-MM-dd") LocalDate date,
        @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "HH:mm") LocalTime startTime,
        @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "HH:mm") LocalTime endTime
) {

    // 종료 시각은 시작 시각 + 휴강한 회차의 수업 길이다.
    public static MakeupCandidate of(LocalDate date, LocalTime startTime, Duration lessonLength) {
        return new MakeupCandidate(date, startTime, startTime.plus(lessonLength));
    }

    // 시작 시각이 지난 후보는 고를 수 없다. 만료는 서버 시각으로 계산한다.
    public boolean isExpiredAt(LocalDateTime now) {
        return !LocalDateTime.of(date, startTime).isAfter(now);
    }
}
