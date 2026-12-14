package com.sudam.domain.tutoring.service;

import com.sudam.domain.invoice.entity.Invoice;
import com.sudam.domain.settlement.service.InvoiceAmountCalculator;
import com.sudam.domain.tutoring.entity.TutoringPolicy;
import com.sudam.domain.tutoring.enums.PaymentTiming;

/**
 * 수업 종료(7.1.2) 금액 계산. 종료 시트 문구(학생 상세 endPreview)와 종료 API가 같은 값을 쓰도록 한곳에 둔다.
 * <ul>
 *   <li>후불: 인정 n회 × 회당 단가를 '마지막 정산'으로 청구한다.</li>
 *   <li>선불 · 받은 돈이 진행한 회차 값(n회 × 회당 단가)보다 적음(입금 전 포함): 청구액을 n회 × 회당 단가로 바꾼다 (돌려 드릴 금액 없음).</li>
 *   <li>선불 · 받은 돈이 진행한 회차 값 이상: 받은 돈으로 청구를 마감하고, 받은 돈 − 진행한 회차 값을 앱 밖에서 돌려 드린다.
 *       다 받았으면 명세대로 남은 회차 × 회당 단가와 같다(원 미만 버림 차이로 넘지 않게 그 값을 상한으로 둔다).</li>
 * </ul>
 */
public final class TutoringEndCalculator {

    private TutoringEndCalculator() {
    }

    /**
     * @param recognizedCount  이번 사이클 인정 회차 n
     * @param finalAmount      종료 후 이번 사이클 청구액 (후불 마지막 정산 · 선불 바뀐 청구액 · 선불 받은 돈)
     * @param refundableAmount 앱 밖에서 돌려 드릴 금액. 돌려 드릴 것이 없으면 0
     * @param prepaidPaid      선불이고 받은 돈이 진행한 회차 값 이상이라 돌려 드리는 경우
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
        int paid = prepaidInvoice == null ? 0 : prepaidInvoice.paidAmount();
        if (paid > 0 && paid >= shortfall) {
            int refundable = Math.min(Math.max(0, target - recognized) * unitPrice, paid - shortfall);
            return new Result(recognized, target, unitPrice, PaymentTiming.PREPAID, paid, refundable, true);
        }
        return new Result(recognized, target, unitPrice, PaymentTiming.PREPAID, shortfall, 0, false);
    }
}
