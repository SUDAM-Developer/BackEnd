package com.sudam.domain.payment.event;

import com.sudam.domain.payment.enums.PaymentProduct;

/**
 * 결제 요청을 승인 · 반려했을 때 발행하는 이벤트. 선생님 웹 푸시(8.2.3 '입금 승인' · '반려')를 붙일 자리다.
 * 아직 리스너는 없다. 푸시를 붙일 때 @TransactionalEventListener(AFTER_COMMIT)로 받아 트랜잭션 밖에서 보낸다.
 *
 * @param teacherId        선생님 (= users.id)
 * @param paymentRequestId 결제 요청 ID
 * @param product          상품 (승인 문구가 상품마다 다르다)
 * @param approved         승인이면 true, 반려면 false
 */
public record PaymentRequestProcessedEvent(Long teacherId, Long paymentRequestId, PaymentProduct product,
                                           boolean approved) {
}
