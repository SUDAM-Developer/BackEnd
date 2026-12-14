package com.sudam.domain.payment.dto.request;

import jakarta.validation.constraints.Size;

/**
 * 관리자 반려 (POST /admin/payment-requests/{id}/rejection). 본문은 생략할 수 있다.
 *
 * @param reason 반려 사유 (선택, 200자 이내)
 */
public record RejectPaymentRequest(
        @Size(max = 200, message = "반려 사유는 200자 이내로 입력해 주세요.")
        String reason
) {

    public static RejectPaymentRequest empty() {
        return new RejectPaymentRequest(null);
    }
}
