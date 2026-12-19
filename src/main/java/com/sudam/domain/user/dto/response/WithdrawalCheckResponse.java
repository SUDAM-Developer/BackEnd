package com.sudam.domain.user.dto.response;

import java.util.List;

/**
 * 탈퇴 시트(1.2.3, HI-FI T-39)의 경고 박스에 쓰는 값. 탈퇴 전에 잃게 되는 것만 알려준다.
 *
 * @param pendingConfirmCount   입금 확인 대기(학부모가 [입금했어요]를 누른) 청구 수
 * @param pendingConfirms       그 청구 목록 (요청 순)
 * @param hasPendingPayment     수담 결제(소개서 · 이용권 · 구독)가 승인 대기 중인지
 * @param hasActiveSubscription 구독을 이용 중인지 (유예 기간 포함)
 * @param hasAvailablePass      쓰지 않은 커리큘럼 이용권이 남았는지
 */
public record WithdrawalCheckResponse(
        int pendingConfirmCount,
        List<PendingConfirm> pendingConfirms,
        boolean hasPendingPayment,
        boolean hasActiveSubscription,
        boolean hasAvailablePass
) {

    /**
     * @param invoiceId   청구 ID
     * @param tutoringId  과외 ID
     * @param studentName 학생 이름
     * @param balance     남은 금액 (청구액 - 받은 돈)
     */
    public record PendingConfirm(Long invoiceId, Long tutoringId, String studentName, int balance) {
    }
}
