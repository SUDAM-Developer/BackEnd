package com.sudam.domain.payment.enums;

/**
 * 구독 행의 저장 상태. ENDED는 문의로 해지한 경우만이다. 입금하지 않아 만료된 것은 계산으로 판단한다.
 */
public enum SubscriptionStatus {
    ACTIVE,
    ENDED,
}
