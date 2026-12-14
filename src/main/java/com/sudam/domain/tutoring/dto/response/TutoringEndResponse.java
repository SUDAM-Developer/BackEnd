package com.sudam.domain.tutoring.dto.response;

import com.sudam.domain.tutoring.enums.TutoringStatus;

import java.time.LocalDateTime;

/**
 * 수업 종료 결과 (7.1.2). 토스트 'OO 학생 수업을 종료했어요 · OOO원 청구' (선불 입금이면 '· 남은 k회 OOO원은 직접 돌려 드려요').
 *
 * @param linkExpiresAt 학부모 · 학생 링크 보기 전용 마감 (종료 + 30일)
 * @param settlement    이번 사이클 정산. 인정 회차가 0이면 null
 */
public record TutoringEndResponse(
        Long tutoringId,
        TutoringStatus status,
        LocalDateTime endedAt,
        LocalDateTime linkExpiresAt,
        Settlement settlement
) {

    /**
     * @param reportId         마지막 리포트. 리포트 없이 종료했으면 null
     * @param invoice          후불: 새 '마지막 정산' 청구 · 선불: 이번 사이클 청구. 해당 없으면 null
     * @param refundableAmount 선불이고 이미 입금했으면 남은 회차 × 회당 단가, 아니면 0
     */
    public record Settlement(int recognizedCount, Long reportId, InvoiceItem invoice, int refundableAmount) {
    }

    public record InvoiceItem(Long invoiceId, String invoiceName, int amount) {
    }
}
