package com.sudam.domain.payment.dto.request;

import com.sudam.domain.payment.enums.PaymentProduct;
import jakarta.validation.constraints.NotNull;

/**
 * [입금했어요] (POST /payment-requests).
 *
 * @param product BUNDLE · CURRICULUM_PASS · SUBSCRIPTION
 */
public record CreatePaymentRequest(
        @NotNull(message = "상품을 선택해 주세요.")
        PaymentProduct product
) {
}
