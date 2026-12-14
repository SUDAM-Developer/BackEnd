package com.sudam.domain.payment.enums;

/**
 * 화면에 보이는 구독 상태 (계산값, ERD 9 '구독').
 * NONE 행 없음(학생 1명 무료) / ACTIVE 이용 중 / GRACE 결제일이 지났지만 유예 기간 안 / EXPIRED 만료 또는 해지.
 */
public enum SubscriptionState {
    NONE,
    ACTIVE,
    GRACE,
    EXPIRED,
}
