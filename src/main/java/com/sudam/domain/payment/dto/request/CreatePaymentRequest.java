package com.sudam.domain.payment.dto.request;

import com.sudam.domain.payment.enums.PaymentProduct;
import jakarta.validation.constraints.NotNull;

/**
 * [입금했어요] (POST /payment-requests).
 *
 * @param product BUNDLE · CURRICULUM_PASS · SUBSCRIPTION
 * @param consultStudentId [커리큘럼 초안 받기]에서 왔으면 그 상담 학생 (선택). 승인 후 [커리큘럼 받기]가 이 학생으로 바로 만든다
 */
public record CreatePaymentRequest(
        @NotNull(message = "상품을 선택해 주세요.")
        PaymentProduct product,

        Long consultStudentId
) {
}
