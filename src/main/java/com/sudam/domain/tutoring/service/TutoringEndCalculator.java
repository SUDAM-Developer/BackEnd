package com.sudam.domain.tutoring.service;

import com.sudam.domain.invoice.entity.Invoice;
import com.sudam.domain.settlement.service.InvoiceAmountCalculator;
import com.sudam.domain.tutoring.entity.TutoringPolicy;
import com.sudam.domain.tutoring.enums.PaymentTiming;

/**
 * 수업 종료(7.1.2) 금액 계산. 종료 시트 문구(학생 상세 endPreview)와 종료 API가 같은 값을 쓰도록 한곳에 둔다.
 * <ul>
 *   <li>후불: 인정 n회 × 회당 단가를 '마지막 정산'으로 청구한다.</li>
 *   <li>선불 · 이번 사이클 청구 입금 전: 청구액을 n회 × 회당 단가로 바꾼다 (돌려 드릴 금액 없음).</li>
 *   <li>선불 · 이미 입금: 청구는 그대로, 남은 회차 × 회당 단가를 앱 밖에서 돌려 드린다.</li>
 * </ul>
 */
public final class TutoringEndCalculator {

    private TutoringEndCalculator() {
    }

    /**
     * @param recognizedCount  이번 사이클 인정 회차 n
     * @param finalAmount      종료 후 이번 사이클에 받을 금액 (후불 마지막 정산 · 선불 바뀐 청구액 · 선불 입금이면 기존 청구액)
     * @param refundableAmount 앱 밖에서 돌려 드릴 금액. 선불 입금이 아니면 0
     * @param prepaidPaid      선불 이번 사이클 청구에 입금이 있는지
     */
    public record Result(int recognizedCount, int settlementSessionCount, int unitPrice, PaymentTiming paymentTiming,
                         int finalAmount, int refundableAmount, boolean prepaidPaid) {
    }

    /***
     * 함수 기능: 종료 금액을 계산한다.
     * @param policy         이번 사이클에 적용 중인 정책
     * @param recognized     이번 사이클 인정 회차
     * @param prepaidInvoice 선불 이번 사이클 청구 (FIRST · NEXT, 취소 제외). 후불이거나 없으면 null
     */
    public static Result calculate(TutoringPolicy policy, int recognized, Invoice prepaidInvoice) {
        int unitPrice = Invoice.unitPriceOf(policy);
        int target = policy.getSettlementSessionCnt();
        int shortfall = InvoiceAmountCalculator.shortfall(recognized, policy);
        if (policy.getPaymentTiming() == PaymentTiming.POSTPAID) {
            return new Result(recognized, target, unitPrice, PaymentTiming.POSTPAID, shortfall, 0, false);
        }
        boolean paid = prepaidInvoice != null && prepaidInvoice.paidAmount() > 0;
        if (paid) {
            int refundable = Math.max(0, target - recognized) * unitPrice;
            return new Result(recognized, target, unitPrice, PaymentTiming.PREPAID, prepaidInvoice.getAmount(),
                    refundable, true);
        }
        return new Result(recognized, target, unitPrice, PaymentTiming.PREPAID, shortfall, 0, false);
    }
}
