package com.sudam.domain.tutoring.dto.response;

import com.sudam.domain.payment.dto.response.PaymentRequestResponse;

/**
 * 과외 임시 저장 결과 (POST /tutoring-drafts, T-33 [입금했어요]).
 *
 * @param draftId        저장본 ID ([이어서 만들기] 때 POST /tutorings의 draftId)
 * @param studentName    카드 'OO 과외 · 저장해 둔 정보'
 * @param paymentRequest 함께 만든 구독 결제 요청 (승인 대기)
 */
public record TutoringDraftSaveResponse(Long draftId, String studentName, PaymentRequestResponse paymentRequest) {
}
