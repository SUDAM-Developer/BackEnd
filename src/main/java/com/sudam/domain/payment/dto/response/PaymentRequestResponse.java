package com.sudam.domain.payment.dto.response;

import com.sudam.domain.payment.entity.PaymentRequest;
import com.sudam.domain.payment.enums.PaymentProduct;
import com.sudam.domain.payment.enums.PaymentRequestStatus;

import java.time.LocalDateTime;

/**
 * 선생님이 보는 결제 요청 한 건 (T-32 입금 확인, 설정 '입금 내역').
 *
 * @param status      PENDING 승인 대기 / APPROVED 승인 / REJECTED 확인 못 함
 * @param processedAt 승인 · 반려 시각. 승인 대기면 null
 * @param consultStudentId [커리큘럼 초안 받기]에서 온 결제의 상담 학생. 승인 후 [커리큘럼 받기]가 이 학생으로 만든다
 */
public record PaymentRequestResponse(
        Long paymentRequestId,
        PaymentProduct product,
        String productName,
        int amount,
        String depositorName,
        PaymentRequestStatus status,
        LocalDateTime requestedAt,
        LocalDateTime processedAt,
        Long consultStudentId
) {

    public static PaymentRequestResponse from(PaymentRequest request) {
        return new PaymentRequestResponse(
                request.getId(),
                request.getProduct(),
                request.getProduct().getDisplayName(),
                request.getAmount(),
                request.getDepositorName(),
                request.getStatus(),
                request.getRequestedAt(),
                request.getProcessedAt(),
                request.getConsultStudentId());
    }
}
