package com.sudam.domain.payment.dto.response;

import com.sudam.domain.payment.entity.PaymentRequest;
import com.sudam.domain.payment.enums.PaymentProduct;
import com.sudam.domain.payment.enums.PaymentRequestStatus;

import java.time.LocalDateTime;

/**
 * 관리자 목록의 결제 요청 한 건 (11.5.4).
 *
 * @param teacherName 선생님 프로필 이름
 * @param kakaoEmail  카카오 계정 이메일 (탈퇴했으면 null)
 */
public record AdminPaymentRequestResponse(
        Long paymentRequestId,
        Long teacherId,
        String teacherName,
        String kakaoEmail,
        String depositorName,
        PaymentProduct product,
        String productName,
        int amount,
        PaymentRequestStatus status,
        LocalDateTime requestedAt,
        LocalDateTime processedAt,
        String rejectReason
) {

    // 선생님 · 회원은 호출하는 쪽이 함께 읽어 둔다 (join fetch).
    public static AdminPaymentRequestResponse from(PaymentRequest request) {
        return new AdminPaymentRequestResponse(
                request.getId(),
                request.getTeacher().getId(),
                request.getTeacher().getName(),
                request.getTeacher().getUser().getEmail(),
                request.getDepositorName(),
                request.getProduct(),
                request.getProduct().getDisplayName(),
                request.getAmount(),
                request.getStatus(),
                request.getRequestedAt(),
                request.getProcessedAt(),
                request.getRejectReason());
    }
}
