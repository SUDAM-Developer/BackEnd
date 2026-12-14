package com.sudam.domain.tutoring.service;

import com.sudam.domain.invoice.entity.Invoice;
import com.sudam.domain.invoice.entity.InvoiceSnapshot;
import com.sudam.domain.invoice.enums.InvoiceKind;
import com.sudam.domain.payment.PaymentFixtures;
import com.sudam.domain.tutoring.entity.Tutoring;
import com.sudam.domain.tutoring.entity.TutoringPolicy;
import com.sudam.domain.tutoring.enums.PaymentTiming;
import com.sudam.domain.user.enums.Subject;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("TutoringEndCalculator 수업 종료 금액")
class TutoringEndCalculatorTest {

    private final Tutoring tutoring = Tutoring.builder().teacher(PaymentFixtures.teacher(1L, "한서윤"))
            .subjects(List.of(Subject.ENGLISH)).studentName("윤서아").gradeLevel(10).gradeSchoolYear(2026).build();

    private TutoringPolicy policy(PaymentTiming timing) {
        // 8회 · 370,000원 → 회당 46,250원
        return TutoringPolicy.builder().tutoring(tutoring).effectiveCycleNo(1).settlementSessionCnt(8)
                .paymentTiming(timing).tuitionFee(370_000).bankCode("004").bankName("국민은행")
                .accountNumber("12345678901492").accountHolder("한서윤").build();
    }

    @Test
    @DisplayName("후불은 인정 n회 × 회당 단가가 마지막 정산 금액이다")
    void 후불() {
        TutoringEndCalculator.Result result = TutoringEndCalculator.calculate(policy(PaymentTiming.POSTPAID), 5, null);

        assertThat(result.finalAmount()).isEqualTo(231_250);
        assertThat(result.unitPrice()).isEqualTo(46_250);
        assertThat(result.refundableAmount()).isZero();
        assertThat(result.prepaidPaid()).isFalse();
    }

    @Test
    @DisplayName("선불 입금 전이면 청구액이 n회분으로 바뀌고, 입금했으면 남은 회차만큼 돌려 드린다 (다 진행했으면 0)")
    void 선불() {
        TutoringPolicy policy = policy(PaymentTiming.PREPAID);
        Invoice unpaid = Invoice.issue(policy, 1L, null, InvoiceKind.FIRST, 370_000,
                InvoiceSnapshot.of(policy, null, null, List.of()));
        Invoice paid = Invoice.issue(policy, 1L, null, InvoiceKind.FIRST, 370_000,
                InvoiceSnapshot.of(policy, null, null, List.of()));
        paid.recordPayment(370_000, LocalDateTime.of(2026, 11, 1, 10, 0));

        TutoringEndCalculator.Result before = TutoringEndCalculator.calculate(policy, 6, unpaid);
        TutoringEndCalculator.Result after = TutoringEndCalculator.calculate(policy, 6, paid);
        TutoringEndCalculator.Result done = TutoringEndCalculator.calculate(policy, 8, paid);

        assertThat(before.finalAmount()).isEqualTo(277_500);
        assertThat(before.refundableAmount()).isZero();
        assertThat(after.prepaidPaid()).isTrue();
        assertThat(after.finalAmount()).isEqualTo(370_000);
        assertThat(after.refundableAmount()).isEqualTo(92_500);
        assertThat(done.refundableAmount()).isZero();
    }

    @Test
    @DisplayName("선불 일부 입금: 진행한 회차 값 이상 받았으면 받은 돈으로 마감하고 차액만 돌려 드리고, 덜 받았으면 청구액을 진행분으로 바꾼다")
    void 선불_일부_입금() {
        // 4회 · 200,000원 → 회당 50,000원, 1회 진행 = 50,000원
        TutoringPolicy policy = TutoringPolicy.builder().tutoring(tutoring).effectiveCycleNo(1).settlementSessionCnt(4)
                .paymentTiming(PaymentTiming.PREPAID).tuitionFee(200_000).bankCode("004").bankName("국민은행")
                .accountNumber("12345678901492").accountHolder("한서윤").build();
        Invoice paidMore = Invoice.issue(policy, 1L, null, InvoiceKind.NEXT, 200_000,
                InvoiceSnapshot.of(policy, 4, LocalDate.of(2026, 11, 1), List.of()));
        paidMore.recordPayment(120_000, LocalDateTime.of(2026, 11, 2, 10, 0));
        Invoice paidLess = Invoice.issue(policy, 1L, null, InvoiceKind.NEXT, 200_000,
                InvoiceSnapshot.of(policy, 4, LocalDate.of(2026, 11, 1), List.of()));
        paidLess.recordPayment(30_000, LocalDateTime.of(2026, 11, 2, 10, 0));

        TutoringEndCalculator.Result more = TutoringEndCalculator.calculate(policy, 1, paidMore);
        TutoringEndCalculator.Result less = TutoringEndCalculator.calculate(policy, 1, paidLess);

        assertThat(more.prepaidPaid()).isTrue();
        assertThat(more.finalAmount()).isEqualTo(120_000);
        assertThat(more.refundableAmount()).isEqualTo(70_000);
        assertThat(less.prepaidPaid()).isFalse();
        assertThat(less.finalAmount()).isEqualTo(50_000);
        assertThat(less.refundableAmount()).isZero();
    }
}
