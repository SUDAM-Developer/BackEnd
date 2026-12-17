package com.sudam.domain.payment.event;

import com.sudam.domain.payment.enums.PaymentProduct;

/**
 * 결제 요청을 승인 · 반려했을 때 발행하는 이벤트. push 도메인의 PaymentPushListener가 커밋 뒤(AFTER_COMMIT) 받아
 * 승인일 때만 선생님께 웹 푸시(8.2.3 '입금 승인')를 보낸다. 반려 푸시는 문구가 정해지지 않아 보내지 않는다.
 *
 * @param teacherId        선생님 (= users.id)
 * @param paymentRequestId 결제 요청 ID
 * @param product          상품 (승인 문구가 상품마다 다르다)
 * @param approved         승인이면 true, 반려면 false
 */
public record PaymentRequestProcessedEvent(Long teacherId, Long paymentRequestId, PaymentProduct product,
                                           boolean approved) {
}
