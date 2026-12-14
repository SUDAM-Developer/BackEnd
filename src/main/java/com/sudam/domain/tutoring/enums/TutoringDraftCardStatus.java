package com.sudam.domain.tutoring.enums;

/**
 * 학생 탭 '저장해 둔 과외' 카드 상태 (계산값, 7.1.1 · 1.2.2).
 * PENDING 구독 입금 확인 중 / APPROVED 구독 이용 중 · 유예 → [이어서 만들기] /
 * REJECTED 가장 최근 구독 요청이 반려 → [다시 입금했어요] / PAYMENT_REQUIRED 그 외 (구독 만료 등).
 */
public enum TutoringDraftCardStatus {
    PENDING,
    APPROVED,
    REJECTED,
    PAYMENT_REQUIRED,
}
