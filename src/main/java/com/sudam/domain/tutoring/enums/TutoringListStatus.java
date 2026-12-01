package com.sudam.domain.tutoring.enums;

import java.util.EnumSet;
import java.util.Set;

/**
 * 학생 목록(GET /tutorings)의 status 쿼리 파라미터. ALL은 과외 상태가 아니라 필터 값이라 TutoringStatus와 나눈다.
 */
public enum TutoringListStatus {
    ACTIVE(EnumSet.of(TutoringStatus.ACTIVE)), // 수업 중 (기본)
    ENDED(EnumSet.of(TutoringStatus.ENDED)), // '종료' 목록
    ALL(EnumSet.allOf(TutoringStatus.class));

    private final Set<TutoringStatus> statuses;

    TutoringListStatus(Set<TutoringStatus> statuses) {
        this.statuses = statuses;
    }

    public Set<TutoringStatus> statuses() {
        return Set.copyOf(statuses);
    }
}
