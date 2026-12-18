package com.sudam.domain.invoice.dto.response;

import com.sudam.domain.invoice.entity.Invoice;
import com.sudam.domain.invoice.entity.InvoiceAmountAdjustment;
import com.sudam.domain.invoice.enums.InvoiceStatus;
import com.sudam.domain.tutoring.entity.Tutoring;
import com.sudam.domain.tutoring.enums.PaymentTiming;

import java.time.LocalDateTime;
import java.util.Comparator;

/**
 * 학부모가 카카오톡 교육비 링크로 여는 교육비 카드 (Hi-fi L-04 교육비 블록).
 * 학부모 화면은 [계좌 복사]가 있어 계좌번호 전체를 담는다 (피그마 댓글 11-27: 학부모 화면은 전체 번호 노출).
 *
 * @param invoiceId              청구 ID
 * @param invoiceName            '첫 8회차' · '다음 8회차' · '이번 8회차' · '마지막 정산'
 * @param studentName            학생 이름
 * @param teacherName            선생님 이름
 * @param amount                 최종 교육비 (수정 반영)
 * @param paymentTiming          선불 / 후불
 * @param settlementSessionCount 정산 회차 (청구 시점)
 * @param adjustmentReason       마지막 금액 수정 사유. 고친 적 없으면 null
 * @param status                 PENDING · CONFIRM_REQUESTED · PARTIAL · PAID
 * @param paidAmount             선생님이 확인한 입금 합계
 * @param balance                남은 금액. 다 받았으면 0 이하
 * @param previousUnpaidAmount   지난 미납 잔액. 같은 과외의 앞선 청구(취소 제외) 잔액 합, amount에 더하지 않고 별도 줄 (9.2.4)
 * @param confirmRequestedAt     [입금했어요]를 누른 시각. 없으면 null
 * @param account                입금 계좌 (청구 시점)
 */
public record ParentInvoiceResponse(
        Long invoiceId,
        String invoiceName,
        String studentName,
        String teacherName,
        int amount,
        PaymentTiming paymentTiming,
        int settlementSessionCount,
        String adjustmentReason,
        InvoiceStatus status,
        int paidAmount,
        int balance,
        int previousUnpaidAmount,
        LocalDateTime confirmRequestedAt,
        Account account
) {

    public record Account(String bankCode, String bankName, String accountNumber, String accountHolder) {
    }

    /***
     * 함수 기능: 청구를 학부모 교육비 카드로 옮긴다. 이름은 학부모 링크의 과외(선생님 fetch join)에서 가져온다.
     * @param invoice  링크의 과외 청구
     * @param tutoring 링크의 과외
     * @param previousUnpaidAmount 지난 미납 잔액 (PreviousUnpaidAmountReader가 계산)
     * @return 교육비 카드
     */
    public static ParentInvoiceResponse of(Invoice invoice, Tutoring tutoring, int previousUnpaidAmount) {
        // 저장 순서(id)대로 세워 마지막 수정 사유를 고른다. 저장 전 행(id NULL)은 뒤로 가고, 같으면 추가한 순서를 지킨다.
        String adjustmentReason = invoice.getAdjustments().stream()
                .sorted(Comparator.comparing(InvoiceAmountAdjustment::getId,
                        Comparator.nullsLast(Comparator.naturalOrder())))
                .reduce((earlier, later) -> later)
                .map(InvoiceAmountAdjustment::getReason)
                .orElse(null);
        return new ParentInvoiceResponse(invoice.getId(), invoice.displayName(), tutoring.getStudentName(),
                tutoring.getTeacher().getName(), invoice.getAmount(), invoice.getPaymentTiming(),
                invoice.getSettlementSessionCnt(), adjustmentReason, invoice.getStatus(), invoice.paidAmount(),
                invoice.balance(), previousUnpaidAmount, invoice.getConfirmRequestedAt(),
                new Account(invoice.getBankCode(), invoice.getBankName(), invoice.getAccountNumber(),
                        invoice.getAccountHolder()));
    }
}
