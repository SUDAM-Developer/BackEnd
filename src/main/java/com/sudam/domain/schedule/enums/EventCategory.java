package com.sudam.domain.schedule.enums;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/**
 * 선생님 일정 종류 (5.1.3). 학부모 공유 스위치 기본값은 학교 시험 · 상담만 켬이다 (프론트가 정한다).
 */
@Getter
@RequiredArgsConstructor
public enum EventCategory {

    EXAM("학교 시험"),
    TEXTBOOK_FEE("교재비"),
    BIRTHDAY("생일"),
    CONSULT("상담"),
    ETC("기타"),
    ;

    private final String displayName;
}
