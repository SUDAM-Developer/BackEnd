package com.sudam.domain.session.enums;

/**
 * 수업 시간 바꾸기 요청 상태 (ERD session_time_changes): 공유 창 열림 / 카톡 보냄 → 회차에 반영 / 다른 요청으로 대체 · 반영 실패.
 */
public enum TimeChangeStatus {
    REQUESTED,
    APPLIED,
    CANCELED,
}
