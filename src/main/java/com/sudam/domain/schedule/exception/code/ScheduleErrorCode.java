package com.sudam.domain.schedule.exception.code;

import com.sudam.global.exception.code.BaseErrorCode;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;

@Getter
@RequiredArgsConstructor
public enum ScheduleErrorCode implements BaseErrorCode {

    // Notion 명세의 TUTORING404_1. 저장소 코드 규칙(도메인 + 상태 + 순번)을 따른다 (D9).
    TUTORING_NOT_FOUND(HttpStatus.NOT_FOUND, "SCHEDULE404_1", "확인할 수 없는 과외입니다."),
    EVENT_NOT_FOUND(HttpStatus.NOT_FOUND, "SCHEDULE404_2", "일정을 찾을 수 없습니다."),
    TEACHER_PROFILE_NOT_FOUND(HttpStatus.NOT_FOUND, "SCHEDULE404_3", "선생님 프로필을 찾을 수 없습니다."),
    CALENDAR_NOT_FOUND(HttpStatus.NOT_FOUND, "SCHEDULE404_4", "캘린더 구독 주소를 찾을 수 없습니다."),
    PARENT_LINK_REQUIRED(HttpStatus.CONFLICT, "SCHEDULE409_1", "학부모님이 초대를 수락한 학생만 학부모님 링크에 보일 수 있어요."),
    ;

    private final HttpStatus status;
    private final String code;
    private final String message;
}
