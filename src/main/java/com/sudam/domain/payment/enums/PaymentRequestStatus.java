package com.sudam.domain.payment.enums;

/**
 * 결제 요청 상태. 승인 대기 → 승인 / 확인 못 함(반려). 처리된 요청은 다시 바뀌지 않는다.
 */
public enum PaymentRequestStatus {
    PENDING,
    APPROVED,
    REJECTED,
}
