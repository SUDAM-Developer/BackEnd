package com.sudam.domain.session.enums;

// 휴강 사유
public enum CancelReason {
    STUDENT_SAME_DAY, // 학생 당일 취소
    STUDENT_ADVANCE, // 학생 사전 취소
    TEACHER, // 선생님 사정
    HOLIDAY // 공휴일
}
