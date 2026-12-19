package com.sudam.domain.invoice.service;

import com.sudam.domain.invoice.entity.Invoice;
import com.sudam.domain.invoice.entity.InvoiceSnapshot;
import com.sudam.domain.invoice.enums.InvoiceKind;
import com.sudam.domain.invoice.repository.InvoiceRepository;
import com.sudam.domain.tutoring.entity.Tutoring;
import com.sudam.domain.tutoring.entity.TutoringPolicy;
import com.sudam.domain.tutoring.enums.PaymentTiming;
import com.sudam.domain.user.entity.TeacherProfile;
import com.sudam.domain.user.entity.User;
import com.sudam.domain.user.enums.Provider;
import com.sudam.domain.user.enums.Subject;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;

@ExtendWith(MockitoExtension.class)
@DisplayName("PreviousUnpaidAmountReader 지난 미납 잔액")
class PreviousUnpaidAmountReaderTest {

    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 18, 10, 0);

    @Mock
    private InvoiceRepository invoiceRepository;

    @InjectMocks
    private PreviousUnpaidAmountReader reader;

    @Test
    @DisplayName("같은 과외에서 먼저 만든 청구들의 잔액(일부 입금은 남은 금액)을 더한다")
    void 앞선_청구_잔액_합() {
        // given
        Tutoring tutoring = tutoring(10L);
        Invoice pending = invoice(1L, tutoring, 300_000);
        Invoice partial = invoice(2L, tutoring, 300_000);
        partial.recordPayment(100_000, NOW);
        Invoice target = invoice(3L, tutoring, 360_000);
        given(invoiceRepository.findAllByTutoringIdAndStatusIn(10L, InvoiceService.UNSETTLED_STATUSES))
                .willReturn(List.of(pending, partial, target));

        // when
        int amount = reader.read(target);

        // then
        assertThat(amount).isEqualTo(500_000);
    }

    @Test
    @DisplayName("앞선 청구가 없으면 0이다 (자기 자신의 잔액은 더하지 않는다)")
    void 앞선_청구_없음() {
        // given
        Tutoring tutoring = tutoring(10L);
        Invoice target = invoice(3L, tutoring, 360_000);
        given(invoiceRepository.findAllByTutoringIdAndStatusIn(10L, InvoiceService.UNSETTLED_STATUSES))
                .willReturn(List.of(target));

        // when
        int amount = reader.read(target);

        // then
        assertThat(amount).isZero();
    }

    @Test
    @DisplayName("더 나중에 만든 청구와 다른 과외 청구의 잔액은 더하지 않는다")
    void 나중_청구와_다른_과외_제외() {
        // given
        Tutoring tutoring = tutoring(10L);
        Invoice target = invoice(3L, tutoring, 360_000);
        Invoice later = invoice(4L, tutoring, 360_000);
        Invoice otherTutoring = invoice(1L, tutoring(20L), 200_000);

        // when
        int amount = PreviousUnpaidAmountReader.sum(target, List.of(target, later, otherTutoring));

        // then
        assertThat(amount).isZero();
    }

    private static Tutoring tutoring(Long id) {
        TeacherProfile teacher = TeacherProfile.create(
                User.createTeacher(Provider.KAKAO, "kakao-1", "teacher1@sudam.app"), "한서윤", List.of(Subject.MATH), null);
        Tutoring tutoring = Tutoring.builder()
                .teacher(teacher)
                .subjects(List.of(Subject.MATH))
                .studentName("서아")
                .gradeLevel(10)
                .gradeSchoolYear(2026)
                .build();
        ReflectionTestUtils.setField(tutoring, "id", id);
        return tutoring;
    }

    private static Invoice invoice(Long id, Tutoring tutoring, int amount) {
        TutoringPolicy policy = TutoringPolicy.builder()
                .tutoring(tutoring)
                .effectiveCycleNo(1)
                .settlementSessionCnt(8)
                .paymentTiming(PaymentTiming.POSTPAID)
                .tuitionFee(400_000)
                .bankCode("004")
                .bankName("국민")
                .accountNumber("123456-01-491492")
                .accountHolder("한서윤")
                .build();
        Invoice invoice = Invoice.issue(policy, 1L, null, InvoiceKind.CURRENT, amount,
                InvoiceSnapshot.of(policy, 8, null, null));
        ReflectionTestUtils.setField(invoice, "id", id);
        return invoice;
    }
}
