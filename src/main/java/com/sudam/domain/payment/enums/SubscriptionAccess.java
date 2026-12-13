package com.sudam.domain.payment.enums;

/**
 * 새 과외를 만들 때 구독 쪽 판단 (1.2.2, ERD tutoring.md '구독 판단').
 * USABLE 이용 중 · 유예 / PENDING 구독 결제 승인 대기 / REQUIRED 그 외 (없음 · 만료 · 해지).
 */
public enum SubscriptionAccess {
    USABLE,
    PENDING,
    REQUIRED,
}
