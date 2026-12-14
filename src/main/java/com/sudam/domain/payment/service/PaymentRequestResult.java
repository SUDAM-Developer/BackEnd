package com.sudam.domain.payment.service;

import com.sudam.domain.payment.dto.response.PaymentRequestResponse;

/**
 * [입금했어요] 처리 결과.
 *
 * @param response 새로 만든 요청 또는 이미 승인 대기 중이던 같은 상품 요청
 * @param created  이번에 새로 만들었으면 true (201), 기존 요청이면 false (200)
 */
public record PaymentRequestResult(PaymentRequestResponse response, boolean created) {
}
