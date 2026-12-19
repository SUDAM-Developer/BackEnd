package com.sudam.domain.invoice.service;

import com.sudam.domain.invoice.dto.response.ParentInvoiceResponse;
import com.sudam.domain.invoice.entity.Invoice;
import com.sudam.domain.invoice.entity.InvoiceSnapshot;
import com.sudam.domain.invoice.enums.AdjustedBy;
import com.sudam.domain.invoice.enums.InvoiceKind;
import com.sudam.domain.invoice.enums.InvoiceStatus;
import com.sudam.domain.invoice.exception.InvoiceException;
import com.sudam.domain.invoice.repository.InvoiceRepository;
import com.sudam.domain.participant.entity.Participant;
import com.sudam.domain.participant.enums.ParticipantLabel;
import com.sudam.domain.participant.exception.ParticipantException;
import com.sudam.domain.participant.exception.code.ParticipantErrorCode;
import com.sudam.domain.participant.service.ParticipantLinkService;
import com.sudam.domain.push.service.PushNotificationService;
import com.sudam.domain.report.enums.ReportStatus;
import com.sudam.domain.report.repository.SettlementReportRepository;
import com.sudam.domain.tutoring.entity.Tutoring;
import com.sudam.domain.tutoring.entity.TutoringPolicy;
import com.sudam.domain.tutoring.enums.PaymentTiming;
import com.sudam.domain.user.entity.TeacherProfile;
import com.sudam.domain.user.entity.User;
import com.sudam.domain.user.enums.Provider;
import com.sudam.domain.user.enums.Subject;
import com.sudam.global.exception.ProjectException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;

@ExtendWith(MockitoExtension.class)
@DisplayName("ParentInvoiceService 학부모 링크로 교육비 열기 · [입금했어요]")
class ParentInvoiceServiceTest {

    private static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");
    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 14, 21, 5);
    private static final String TOKEN = "mother-token";
    private static final Long INVOICE_ID = 301L;

    @Mock private ParticipantLinkService participantLinkService;
    @Mock private InvoiceRepository invoiceRepository;
    @Mock private SettlementReportRepository settlementReportRepository;
    @Mock private PreviousUnpaidAmountReader previousUnpaidAmountReader;
    @Mock private PushNotificationService pushNotificationService;

    private ParentInvoiceService parentInvoiceService;
    private Tutoring tutoring;
    private Participant parent;
    private Invoice invoice;

    @BeforeEach
    void setUp() {
        parentInvoiceService = new ParentInvoiceService(participantLinkService, invoiceRepository,
                settlementReportRepository, previousUnpaidAmountReader, pushNotificationService,
                Clock.fixed(NOW.atZone(SEOUL).toInstant(), SEOUL));
        tutoring = tutoring(10L);
        parent = withId(Participant.createParent(tutoring, ParticipantLabel.MOTHER, "01000000002"), 31L);
        invoice = withId(invoice(tutoring), INVOICE_ID);
    }

    @Nested
    @DisplayName("교육비 열기")
    class Get {

        @Test
        @DisplayName("열면 초대를 수락한 뒤 교육비 · 정산 단위 · 전체 계좌번호 · 입금 상태 · 지난 미납 잔액을 돌려준다")
        void 열면_초대_수락_후_교육비를_돌려준다() {
            // given
            given(participantLinkService.resolveParent(TOKEN)).willReturn(parent);
            given(invoiceRepository.findById(INVOICE_ID)).willReturn(Optional.of(invoice));
            given(previousUnpaidAmountReader.read(invoice)).willReturn(50_000);

            // when
            ParentInvoiceResponse response = parentInvoiceService.get(TOKEN, INVOICE_ID);

            // then
            InOrder order = inOrder(participantLinkService);
            order.verify(participantLinkService).resolveParent(TOKEN);
            order.verify(participantLinkService).acceptInvite(parent);
            assertThat(response.invoiceId()).isEqualTo(INVOICE_ID);
            assertThat(response.invoiceName()).isEqualTo("다음 8회차");
            assertThat(response.studentName()).isEqualTo("윤서아");
            assertThat(response.teacherName()).isEqualTo("한서윤");
            assertThat(response.amount()).isEqualTo(360_000);
            assertThat(response.paymentTiming()).isEqualTo(PaymentTiming.PREPAID);
            assertThat(response.settlementSessionCount()).isEqualTo(8);
            assertThat(response.adjustmentReason()).isNull();
            assertThat(response.status()).isEqualTo(InvoiceStatus.PENDING);
            assertThat(response.paidAmount()).isZero();
            assertThat(response.balance()).isEqualTo(360_000);
            assertThat(response.previousUnpaidAmount()).isEqualTo(50_000);
            assertThat(response.confirmRequestedAt()).isNull();
            assertThat(response.account()).isEqualTo(
                    new ParentInvoiceResponse.Account("004", "국민은행", "12345678901492", "한서윤"));
        }

        @Test
        @DisplayName("금액을 여러 번 고쳤으면 마지막 수정 사유를, 일부 입금이면 받은 금액 · 남은 금액을 돌려준다")
        void 수정_사유와_일부_입금() {
            // given
            invoice.adjustAmount(330_000, "교재비 제외", AdjustedBy.TEACHER);
            invoice.adjustAmount(315_000, "휴강 1회 차감", AdjustedBy.TEACHER);
            invoice.recordPayment(100_000, NOW.minusDays(1));
            given(participantLinkService.resolveParent(TOKEN)).willReturn(parent);
            given(invoiceRepository.findById(INVOICE_ID)).willReturn(Optional.of(invoice));

            // when
            ParentInvoiceResponse response = parentInvoiceService.get(TOKEN, INVOICE_ID);

            // then
            assertThat(response.amount()).isEqualTo(315_000);
            assertThat(response.adjustmentReason()).isEqualTo("휴강 1회 차감");
            assertThat(response.status()).isEqualTo(InvoiceStatus.PARTIAL);
            assertThat(response.paidAmount()).isEqualTo(100_000);
            assertThat(response.balance()).isEqualTo(215_000);
        }

        @Test
        @DisplayName("다른 과외의 청구면 INVOICE404_1이다")
        void 다른_과외_청구() {
            // given
            Invoice other = withId(invoice(tutoring(99L)), INVOICE_ID);
            given(participantLinkService.resolveParent(TOKEN)).willReturn(parent);
            given(invoiceRepository.findById(INVOICE_ID)).willReturn(Optional.of(other));

            // when & then
            assertErrorCode(() -> parentInvoiceService.get(TOKEN, INVOICE_ID), "INVOICE404_1");
        }

        @Test
        @DisplayName("취소된 청구면 INVOICE404_1이다")
        void 취소된_청구() {
            // given
            invoice.cancel(NOW.minusDays(1));
            given(participantLinkService.resolveParent(TOKEN)).willReturn(parent);
            given(invoiceRepository.findById(INVOICE_ID)).willReturn(Optional.of(invoice));

            // when & then
            assertErrorCode(() -> parentInvoiceService.get(TOKEN, INVOICE_ID), "INVOICE404_1");
        }

        @Test
        @DisplayName("링크가 올바르지 않으면 PARTICIPANT404_1이 그대로 나가고 초대 수락은 하지 않는다")
        void 링크_오류() {
            // given
            given(participantLinkService.resolveParent(TOKEN))
                    .willThrow(new ParticipantException(ParticipantErrorCode.LINK_NOT_FOUND));

            // when & then
            assertErrorCode(() -> parentInvoiceService.get(TOKEN, INVOICE_ID), "PARTICIPANT404_1");
            then(participantLinkService).should(never()).acceptInvite(any());
            then(invoiceRepository).should(never()).findById(anyLong());
        }
    }

    @Nested
    @DisplayName("함께 보낼 정산 리포트가 있는 청구")
    class WithReport {

        private static final Long REPORT_ID = 21L;

        @Test
        @DisplayName("리포트를 보냈으면 교육비 안내가 열린다")
        void 보낸_리포트의_청구는_열린다() {
            // given
            Invoice reported = withId(invoice(tutoring, REPORT_ID), INVOICE_ID);
            given(participantLinkService.resolveParent(TOKEN)).willReturn(parent);
            given(invoiceRepository.findById(INVOICE_ID)).willReturn(Optional.of(reported));
            given(settlementReportRepository.existsByIdAndStatus(REPORT_ID, ReportStatus.SENT)).willReturn(true);

            // when
            ParentInvoiceResponse response = parentInvoiceService.get(TOKEN, INVOICE_ID);

            // then
            assertThat(response.invoiceId()).isEqualTo(INVOICE_ID);
        }

        @Test
        @DisplayName("리포트를 아직 보내지 않았으면 선생님이 금액을 확인하기 전이라 INVOICE404_1이다")
        void 보내기_전_리포트의_청구는_없음() {
            // given
            Invoice reported = withId(invoice(tutoring, REPORT_ID), INVOICE_ID);
            given(participantLinkService.resolveParent(TOKEN)).willReturn(parent);
            given(invoiceRepository.findById(INVOICE_ID)).willReturn(Optional.of(reported));
            given(settlementReportRepository.existsByIdAndStatus(REPORT_ID, ReportStatus.SENT)).willReturn(false);

            // when & then
            assertErrorCode(() -> parentInvoiceService.get(TOKEN, INVOICE_ID), "INVOICE404_1");
        }

        @Test
        @DisplayName("리포트를 아직 보내지 않았으면 [입금했어요]도 INVOICE404_1이고 상태는 그대로다")
        void 보내기_전_리포트의_청구는_입금했어요_불가() {
            // given
            Invoice reported = withId(invoice(tutoring, REPORT_ID), INVOICE_ID);
            given(participantLinkService.resolveParent(TOKEN)).willReturn(parent);
            given(invoiceRepository.findByIdForUpdate(INVOICE_ID)).willReturn(Optional.of(reported));
            given(settlementReportRepository.existsByIdAndStatus(REPORT_ID, ReportStatus.SENT)).willReturn(false);

            // when & then
            assertErrorCode(() -> parentInvoiceService.requestConfirm(TOKEN, INVOICE_ID), "INVOICE404_1");
            assertThat(reported.getStatus()).isEqualTo(InvoiceStatus.PENDING);
        }
    }

    @Nested
    @DisplayName("[입금했어요]")
    class RequestConfirm {

        @Test
        @DisplayName("입금 대기 청구를 잠가서 확인 대기로 바꾸고 누른 학부모 · 시각을 남긴 뒤 선생님께 푸시를 보낸다. 초대 수락은 하지 않는다")
        void 입금_대기를_확인_대기로() {
            // given
            given(participantLinkService.resolveParent(TOKEN)).willReturn(parent);
            given(invoiceRepository.findByIdForUpdate(INVOICE_ID)).willReturn(Optional.of(invoice));

            // when
            ParentInvoiceResponse response = parentInvoiceService.requestConfirm(TOKEN, INVOICE_ID);

            // then
            assertThat(invoice.getStatus()).isEqualTo(InvoiceStatus.CONFIRM_REQUESTED);
            assertThat(invoice.getConfirmRequestedBy()).isSameAs(parent);
            assertThat(invoice.getConfirmRequestedAt()).isEqualTo(NOW);
            assertThat(response.status()).isEqualTo(InvoiceStatus.CONFIRM_REQUESTED);
            assertThat(response.confirmRequestedAt()).isEqualTo(NOW);
            then(participantLinkService).should(never()).acceptInvite(any());
            then(invoiceRepository).should(never()).findById(anyLong());
            then(pushNotificationService).should().paymentConfirmRequested(1L, "윤서아");
        }

        @Test
        @DisplayName("일부 입금 청구도 확인 대기로 바꿀 수 있다")
        void 일부_입금도_가능() {
            // given
            invoice.recordPayment(100_000, NOW.minusDays(1));
            given(participantLinkService.resolveParent(TOKEN)).willReturn(parent);
            given(invoiceRepository.findByIdForUpdate(INVOICE_ID)).willReturn(Optional.of(invoice));

            // when
            ParentInvoiceResponse response = parentInvoiceService.requestConfirm(TOKEN, INVOICE_ID);

            // then
            assertThat(response.status()).isEqualTo(InvoiceStatus.CONFIRM_REQUESTED);
            assertThat(response.paidAmount()).isEqualTo(100_000);
        }

        @Test
        @DisplayName("이미 확인 대기면 INVOICE409_5이고 먼저 누른 기록은 그대로이며 푸시를 보내지 않는다")
        void 이미_확인_대기() {
            // given
            Participant father = withId(Participant.createParent(tutoring, ParticipantLabel.FATHER, "01000000003"), 32L);
            invoice.requestConfirm(father, NOW.minusHours(1));
            given(participantLinkService.resolveParent(TOKEN)).willReturn(parent);
            given(invoiceRepository.findByIdForUpdate(INVOICE_ID)).willReturn(Optional.of(invoice));

            // when & then
            assertErrorCode(() -> parentInvoiceService.requestConfirm(TOKEN, INVOICE_ID), "INVOICE409_5");
            assertThat(invoice.getConfirmRequestedBy()).isSameAs(father);
            then(pushNotificationService).should(never()).paymentConfirmRequested(any(), any());
        }

        @Test
        @DisplayName("입금 완료 청구면 INVOICE409_5이다")
        void 입금_완료() {
            // given
            invoice.recordPayment(null, NOW.minusDays(1));
            given(participantLinkService.resolveParent(TOKEN)).willReturn(parent);
            given(invoiceRepository.findByIdForUpdate(INVOICE_ID)).willReturn(Optional.of(invoice));

            // when & then
            assertErrorCode(() -> parentInvoiceService.requestConfirm(TOKEN, INVOICE_ID), "INVOICE409_5");
        }

        @Test
        @DisplayName("취소된 청구 · 다른 과외 청구면 INVOICE404_1이다")
        void 취소_다른_과외() {
            // given
            invoice.cancel(NOW.minusDays(1));
            Invoice other = withId(invoice(tutoring(99L)), 302L);
            given(participantLinkService.resolveParent(TOKEN)).willReturn(parent);
            given(invoiceRepository.findByIdForUpdate(INVOICE_ID)).willReturn(Optional.of(invoice));
            given(invoiceRepository.findByIdForUpdate(302L)).willReturn(Optional.of(other));

            // when & then
            assertErrorCode(() -> parentInvoiceService.requestConfirm(TOKEN, INVOICE_ID), "INVOICE404_1");
            assertErrorCode(() -> parentInvoiceService.requestConfirm(TOKEN, 302L), "INVOICE404_1");
            assertThat(other.getStatus()).isEqualTo(InvoiceStatus.PENDING);
        }

        @Test
        @DisplayName("링크가 올바르지 않으면 PARTICIPANT404_1이고 청구를 잠그지 않는다")
        void 링크_오류() {
            // given
            given(participantLinkService.resolveParent(TOKEN))
                    .willThrow(new ParticipantException(ParticipantErrorCode.LINK_NOT_FOUND));

            // when & then
            assertErrorCode(() -> parentInvoiceService.requestConfirm(TOKEN, INVOICE_ID), "PARTICIPANT404_1");
            then(invoiceRepository).should(never()).findByIdForUpdate(anyLong());
        }
    }

    // ===== 픽스처 =====

    private static void assertErrorCode(org.assertj.core.api.ThrowableAssert.ThrowingCallable call, String code) {
        assertThatThrownBy(call)
                .isInstanceOf(ProjectException.class)
                .extracting(e -> ((ProjectException) e).getErrorCode().getCode())
                .isEqualTo(code);
    }

    private static Tutoring tutoring(Long id) {
        TeacherProfile teacher = withId(TeacherProfile.create(
                User.createTeacher(Provider.KAKAO, "kakao-1", "teacher@sudam.app"), "한서윤",
                List.of(Subject.ENGLISH), null), 1L);
        return withId(Tutoring.builder().teacher(teacher).subjects(List.of(Subject.ENGLISH))
                .studentName("윤서아").gradeLevel(10).gradeSchoolYear(2026).build(), id);
    }

    private static Invoice invoice(Tutoring tutoring) {
        return invoice(tutoring, null);
    }

    private static Invoice invoice(Tutoring tutoring, Long reportId) {
        TutoringPolicy policy = TutoringPolicy.builder().tutoring(tutoring).effectiveCycleNo(1)
                .settlementSessionCnt(8).paymentTiming(PaymentTiming.PREPAID).tuitionFee(360_000)
                .bankCode("004").bankName("국민은행").accountNumber("123456-78-901492").accountHolder("한서윤").build();
        return Invoice.issue(policy, 2L, reportId, InvoiceKind.NEXT, 360_000,
                InvoiceSnapshot.of(policy, 8, LocalDate.of(2026, 12, 1), List.of()));
    }

    private static <T> T withId(T entity, Long id) {
        ReflectionTestUtils.setField(entity, "id", id);
        return entity;
    }
}
