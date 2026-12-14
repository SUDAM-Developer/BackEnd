package com.sudam.domain.schedule.enums;

/**
 * 캘린더 구독 주인: 선생님 본인(5.1.2) / 학부모 링크(9.2.3) / 수업 계획서 화면(9.2.5).
 * 지금은 TEACHER만 발급한다.
 */
public enum CalendarOwnerType {
    TEACHER,
    PARTICIPANT,
    PLAN,
}
