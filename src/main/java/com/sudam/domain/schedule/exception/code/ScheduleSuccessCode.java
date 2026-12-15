package com.sudam.domain.schedule.exception.code;

import com.sudam.global.exception.code.BaseSuccessCode;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;

@Getter
@RequiredArgsConstructor
public enum ScheduleSuccessCode implements BaseSuccessCode {

    MONTHLY_FOUND(HttpStatus.OK, "SCHEDULE200_1", "한 달 달력이 성공적으로 조회되었습니다."),
    DAILY_FOUND(HttpStatus.OK, "SCHEDULE200_2", "그날 일정이 성공적으로 조회되었습니다."),
    EVENT_UPDATED(HttpStatus.OK, "SCHEDULE200_3", "일정을 수정했습니다."),
    EVENT_DELETED(HttpStatus.OK, "SCHEDULE200_4", "일정을 삭제했습니다."),
    CALENDAR_SUBSCRIPTION_FOUND(HttpStatus.OK, "SCHEDULE200_5", "캘린더 구독 주소를 조회했습니다."),
    CALENDAR_SUBSCRIPTION_REISSUED(HttpStatus.OK, "SCHEDULE200_6", "캘린더 구독 주소를 다시 발급했습니다."),
    PARENT_CALENDAR_SUBSCRIPTION_FOUND(HttpStatus.OK, "SCHEDULE200_7", "학부모 캘린더 구독 주소를 조회했습니다."),
    EVENT_CREATED(HttpStatus.CREATED, "SCHEDULE201_1", "일정을 추가했습니다."),
    ;

    private final HttpStatus status;
    private final String code;
    private final String message;
}
