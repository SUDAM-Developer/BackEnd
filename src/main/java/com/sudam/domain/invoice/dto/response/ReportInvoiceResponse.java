package com.sudam.domain.invoice.dto.response;

import com.sudam.domain.invoice.entity.Invoice;
import com.sudam.domain.invoice.entity.InvoiceSnapshot;
import com.sudam.domain.tutoring.enums.PaymentTiming;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Builder;

import java.time.LocalDate;

// 정산 리포트의 교육비 안내 블록.
@Builder
public record ReportInvoiceResponse(
        @Schema(description = "청구 ID", example = "301")
        Long invoiceId, // 청구 ID

        @Schema(description = "선불 PREPAID / 후불 POSTPAID", example = "PREPAID")
        PaymentTiming paymentTiming, // 선불 / 후불 (청구 스냅샷 컬럼)

        @Schema(description = "정산 회차", example = "8")
        Integer settlementSessionCnt, // 정산 회차 (청구 스냅샷 컬럼)

        @Schema(description = "정산한 사이클의 첫 인정 회차 날짜 (yyyy-MM-dd). 선불 첫 청구(FIRST)는 null",
                example = "2026-09-14", nullable = true)
        LocalDate billedCycleStartDate, // 정산한 사이클의 첫 인정 회차 날짜 (스냅샷 cycleStartDate). 정산 없이 만든 청구(FIRST)는 null

        @Schema(description = "회당 단가(원)", example = "45000")
        Integer unitPrice, // 회당 단가 (수업료 ÷ 정산 회차, 원 미만 버림)

        @Schema(description = "휴강 수", example = "0")
        Integer canceledCount, // 스냅샷 휴강 내역 개수

        @Schema(description = "차감 금액(원) = max(0, 정산 회차 × 단가 − 자동 계산 금액)", example = "0")
        Integer deductionAmount, // 정산 회차 × 단가에서 자동 계산 금액이 모자란 만큼. 최소 0

        @Schema(description = "자동 계산 금액(원)", example = "360000")
        Integer calculatedAmount, // 자동 계산 금액. 교육비를 수정해도 바뀌지 않는다

        @Schema(description = "최종 금액(원). 교육비 수정 반영", example = "375000")
        Integer amount, // 최종 금액 (교육비 수정 반영)

        @Schema(description = "마지막 교육비 수정 사유. 고친 적 없으면 null", example = "교재비 15,000원 추가", nullable = true)
        String adjustmentReason, // 마지막 금액 수정 사유 (학부모 교육비 화면과 같은 값). 고친 적 없으면 null

        @Schema(description = "지난 미납 잔액(원). 같은 과외의 앞선 청구(취소 제외) 잔액 합. amount에 더하지 않고 별도 줄로 보여 준다",
                example = "0")
        Integer previousUnpaidAmount, // 지난 미납 잔액 (6.1.2 별도 줄). GET /invoices의 같은 이름 필드와 같은 계산

        @Schema(description = "인정 회차. 정산 없이 만든 선불 첫 청구(FIRST)는 null", example = "8", nullable = true)
        Integer recognizedCount, // 인정 회차 ('인정 회차 × 회당 단가' 줄). 정산 없이 만든 청구(FIRST)는 null

        @Schema(description = "금융결제원 은행 코드 3자리. 목록에 없는 '기타' 은행은 null", example = "004", nullable = true)
        String bankCode, // 입금 계좌 은행 코드 (청구 시점 스냅샷). 목록에 없는 '기타' 은행은 null

        @Schema(description = "은행 이름", example = "국민은행")
        String bankName, // 입금 계좌 은행 이름 (청구 시점 스냅샷)

        @Schema(description = "계좌번호 전체, 숫자만 (청구 시점 스냅샷)", example = "12345601401492")
        String accountNumber, // 입금 계좌 전체 번호. 학부모가 리포트 화면에서 보고 입금할 수 있게 그대로 보여 준다 (피그마 L-04)

        @Schema(description = "계좌번호 끝 4자리", example = "1492")
        String accountLast4, // 입금 계좌 끝 4자리 (기존 화면 호환)

        @Schema(description = "예금주", example = "한서윤")
        String accountHolder // 예금주 (청구 시점 스냅샷)
) {

    /***
     * 함수 기능: 청구를 정산 리포트 교육비 안내 블록으로 바꾼다.
     * @param invoice              리포트에 붙은 청구
     * @param previousUnpaidAmount 지난 미납 잔액 (PreviousUnpaidAmountReader가 계산)
     * @return 교육비 안내 블록
     */
    public static ReportInvoiceResponse from(Invoice invoice, int previousUnpaidAmount) {
        InvoiceSnapshot snapshot = invoice.getSnapshot();
        int fullAmount = invoice.getSettlementSessionCnt() * invoice.getUnitPrice();
        return ReportInvoiceResponse.builder()
                .invoiceId(invoice.getId())
                .paymentTiming(invoice.getPaymentTiming())
                .settlementSessionCnt(invoice.getSettlementSessionCnt())
                .billedCycleStartDate(snapshot != null ? snapshot.cycleStartDate() : null)
                .unitPrice(invoice.getUnitPrice())
                .canceledCount(snapshot != null ? snapshot.canceledLessons().size() : 0)
                .deductionAmount(Math.max(0, fullAmount - invoice.getCalculatedAmount()))
                .calculatedAmount(invoice.getCalculatedAmount())
                .amount(invoice.getAmount())
                .adjustmentReason(invoice.lastAdjustmentReason().orElse(null))
                .previousUnpaidAmount(previousUnpaidAmount)
                .recognizedCount(invoice.getRecognizedCount())
                .bankCode(invoice.getBankCode())
                .bankName(invoice.getBankName())
                .accountNumber(invoice.getAccountNumber())
                .accountLast4(invoice.getAccountLast4())
                .accountHolder(invoice.getAccountHolder())
                .build();
    }
}
