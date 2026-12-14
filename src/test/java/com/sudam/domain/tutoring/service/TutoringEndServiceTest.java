package com.sudam.domain.tutoring.service;

import org.mockito.InOrder;
import com.sudam.domain.session.repository.SessionRepository;
import com.sudam.domain.cycle.entity.Cycle;
import com.sudam.domain.cycle.enums.CycleStatus;
import com.sudam.domain.cycle.repository.CycleRepository;
import com.sudam.domain.invoice.entity.Invoice;
import com.sudam.domain.invoice.entity.InvoiceSnapshot;
import com.sudam.domain.invoice.enums.AdjustedBy;
import com.sudam.domain.invoice.enums.InvoiceKind;
import com.sudam.domain.invoice.enums.InvoiceStatus;
import com.sudam.domain.invoice.repository.InvoiceRepository;
import com.sudam.domain.makeup.entity.MakeupRequest;
import com.sudam.domain.makeup.repository.MakeupRequestRepository;
import com.sudam.domain.participant.entity.Participant;
import com.sudam.domain.participant.enums.ParticipantLabel;
import com.sudam.domain.participant.repository.ParticipantRepository;
import com.sudam.domain.payment.PaymentFixtures;
import com.sudam.domain.session.entity.SessionTimeChange;
import com.sudam.domain.session.enums.TimeChangeStatus;
import com.sudam.domain.session.repository.SessionTimeChangeRepository;
import com.sudam.domain.settlement.port.CyclePeriod;
import com.sudam.domain.settlement.port.CycleSessionReader;
import com.sudam.domain.settlement.port.SettlementReportCreator;
import com.sudam.domain.tutoring.dto.response.TutoringEndResponse;
import com.sudam.domain.tutoring.entity.Tutoring;
import com.sudam.domain.tutoring.entity.TutoringPolicy;
import com.sudam.domain.tutoring.enums.PaymentTiming;
import com.sudam.domain.tutoring.enums.TutoringStatus;
import com.sudam.domain.tutoring.exception.code.TutoringErrorCode;
import com.sudam.domain.tutoring.repository.TutoringPolicyRepository;
import com.sudam.domain.tutoring.repository.TutoringRepository;
import com.sudam.domain.user.enums.Subject;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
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
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
@DisplayName("TutoringEndService 수업 종료")
class TutoringEndServiceTest {

    private static final Long TEACHER_ID = 1L;
    private static final Long TUTORING_ID = 31L;
    private static final Long CYCLE_ID = 60L;
    private static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");
    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 14, 20, 0);

    @Mock private TutoringRepository tutoringRepository;
    @Mock private TutoringPolicyRepository tutoringPolicyRepository;
    @Mock private CycleRepository cycleRepository;
    @Mock private CycleSessionReader cycleSessionReader;
    @Mock private SettlementReportCreator settlementReportCreator;
    @Mock private InvoiceRepository invoiceRepository;
    @Mock private ParticipantRepository participantRepository;
    @Mock private MakeupRequestRepository makeupRequestRepository;
    @Mock private SessionTimeChangeRepository timeChangeRepository;
    @Mock private SessionRepository sessionRepository;

    private TutoringEndService service;
    private Tutoring tutoring;
    private Cycle cycle;
    private Participant parent;

    @BeforeEach
    void setUp() {
        Clock clock = Clock.fixed(NOW.atZone(SEOUL).toInstant(), SEOUL);
        service = new TutoringEndService(tutoringRepository, tutoringPolicyRepository, cycleRepository,
                cycleSessionReader, settlementReportCreator, invoiceRepository, participantRepository,
                makeupRequestRepository, timeChangeRepository, sessionRepository, clock);
        tutoring = Tutoring.builder().teacher(PaymentFixtures.teacher(TEACHER_ID, "한서윤"))
                .subjects(List.of(Subject.ENGLISH)).studentName("윤서아").gradeLevel(10).gradeSchoolYear(2026).build();
        ReflectionTestUtils.setField(tutoring, "id", TUTORING_ID);
        cycle = Cycle.open(tutoring, 2, LocalDateTime.of(2026, 11, 1, 10, 0));
        ReflectionTestUtils.setField(cycle, "id", CYCLE_ID);
        parent = Participant.createParent(tutoring, ParticipantLabel.MOTHER, "010-1111-2222");

        given(tutoringRepository.findByIdForUpdate(TUTORING_ID)).willReturn(Optional.of(tutoring));
        given(cycleRepository.findByTutoringIdAndStatus(TUTORING_ID, CycleStatus.IN_PROGRESS))
                .willReturn(Optional.of(cycle));
        given(participantRepository.findAllByTutoringIdAndRemovedAtIsNullOrderById(TUTORING_ID))
                .willReturn(List.of(parent));
        given(cycleSessionReader.period(TUTORING_ID, CYCLE_ID))
                .willReturn(new CyclePeriod(LocalDate.of(2026, 11, 3), LocalDate.of(2026, 12, 10)));
        given(cycleSessionReader.canceledIn(TUTORING_ID, CYCLE_ID)).willReturn(List.of());
        given(invoiceRepository.save(any(Invoice.class))).willAnswer(invocation -> {
            Invoice invoice = invocation.getArgument(0);
            ReflectionTestUtils.setField(invoice, "id", 520L);
            return invoice;
        });
        given(settlementReportCreator.create(TUTORING_ID, CYCLE_ID)).willReturn(430L);
    }

    private TutoringPolicy givenPolicy(PaymentTiming timing, int recognized) {
        TutoringPolicy policy = TutoringPolicy.builder().tutoring(tutoring).effectiveCycleNo(1).settlementSessionCnt(8)
                .paymentTiming(timing).tuitionFee(360_000).bankCode("004").bankName("국민은행")
                .accountNumber("12345678901492").accountHolder("한서윤").build();
        given(tutoringPolicyRepository.findAllByTutoringId(TUTORING_ID)).willReturn(List.of(policy));
        given(cycleSessionReader.countRecognized(TUTORING_ID, CYCLE_ID)).willReturn(recognized);
        return policy;
    }

    private Invoice givenPrepaidInvoice(TutoringPolicy policy, int paid) {
        Invoice invoice = Invoice.issue(policy, CYCLE_ID, 400L, InvoiceKind.NEXT, 360_000,
                InvoiceSnapshot.of(policy, 8, LocalDate.of(2026, 9, 1), List.of()));
        ReflectionTestUtils.setField(invoice, "id", 510L);
        if (paid > 0) {
            invoice.recordPayment(paid, NOW.minusDays(10));
        }
        given(invoiceRepository.findFirstByBilledCycleIdAndStatusNotOrderByIdDesc(CYCLE_ID, InvoiceStatus.CANCELED))
                .willReturn(Optional.of(invoice));
        given(invoiceRepository.findByIdForUpdate(510L)).willReturn(Optional.of(invoice));
        return invoice;
    }

    @Test
    @DisplayName("후불 · 인정 5회 · 리포트와 함께: 사이클을 닫고 리포트를 만들고 5 × 45,000원 '마지막 정산'을 청구한 뒤 종료한다")
    void 후불_마지막_정산() {
        // given
        givenPolicy(PaymentTiming.POSTPAID, 5);
        MakeupRequest open = mock(MakeupRequest.class);
        given(makeupRequestRepository.findOpenByTutoringId(any(), any())).willReturn(List.of(open));
        SessionTimeChange requested = mock(SessionTimeChange.class);
        given(timeChangeRepository.findAllByTutoringIdAndStatus(TUTORING_ID, TimeChangeStatus.REQUESTED))
                .willReturn(List.of(requested));
        given(sessionRepository.findScheduledIds(TUTORING_ID)).willReturn(List.of(700L, 701L));

        // when
        TutoringEndResponse response = service.end(TEACHER_ID, TUTORING_ID, true);

        // then
        ArgumentCaptor<Invoice> saved = ArgumentCaptor.forClass(Invoice.class);
        then(invoiceRepository).should().save(saved.capture());
        Invoice invoice = saved.getValue();
        assertThat(invoice.getKind()).isEqualTo(InvoiceKind.FINAL);
        assertThat(invoice.getAmount()).isEqualTo(225_000);
        assertThat(invoice.getRecognizedCount()).isEqualTo(5);
        assertThat(invoice.getBilledCycleId()).isEqualTo(CYCLE_ID);
        assertThat(invoice.getReportId()).isEqualTo(430L);
        assertThat(cycle.getStatus()).isEqualTo(CycleStatus.SETTLED);

        assertThat(tutoring.getStatus()).isEqualTo(TutoringStatus.ENDED);
        assertThat(tutoring.getEndedAt()).isEqualTo(NOW);
        assertThat(parent.getLinkExpiresAt()).isEqualTo(NOW.plusDays(30));
        then(makeupRequestRepository).should().deleteAll(List.of(open));
        then(requested).should().cancel();
        // 저장된 예정 회차는 시간 바꾸기 이력 → 보강 요청 → 회차 순서로 지운다 (FK).
        InOrder order = inOrder(timeChangeRepository, makeupRequestRepository, sessionRepository);
        order.verify(timeChangeRepository).deleteAllBySessionIdIn(List.of(700L, 701L));
        order.verify(makeupRequestRepository).deleteAllByMakeupSessionIdIn(List.of(700L, 701L));
        order.verify(sessionRepository).deleteAllByIdIn(List.of(700L, 701L));

        assertThat(response.status()).isEqualTo(TutoringStatus.ENDED);
        assertThat(response.linkExpiresAt()).isEqualTo(NOW.plusDays(30));
        assertThat(response.settlement()).isEqualTo(new TutoringEndResponse.Settlement(5, 430L,
                new TutoringEndResponse.InvoiceItem(520L, "마지막 정산", 225_000), 0));
    }

    @Test
    @DisplayName("리포트 없이 종료하면 리포트를 만들지 않는다")
    void 리포트_없이() {
        // given
        givenPolicy(PaymentTiming.POSTPAID, 5);

        // when
        TutoringEndResponse response = service.end(TEACHER_ID, TUTORING_ID, false);

        // then
        then(settlementReportCreator).should(never()).create(anyLong(), anyLong());
        assertThat(response.settlement().reportId()).isNull();
        assertThat(cycle.getStatus()).isEqualTo(CycleStatus.SETTLED);
    }

    @Test
    @DisplayName("인정 회차가 0이면 정산 · 리포트 · 청구 없이 종료하고 사이클은 그대로 둔다")
    void 인정_0회() {
        // given
        givenPolicy(PaymentTiming.POSTPAID, 0);

        // when
        TutoringEndResponse response = service.end(TEACHER_ID, TUTORING_ID, true);

        // then
        assertThat(response.settlement()).isNull();
        then(invoiceRepository).should(never()).save(any());
        then(settlementReportCreator).should(never()).create(anyLong(), anyLong());
        assertThat(cycle.getStatus()).isEqualTo(CycleStatus.IN_PROGRESS);
        assertThat(tutoring.getStatus()).isEqualTo(TutoringStatus.ENDED);
        // 지울 예정 회차가 없으면 삭제 쿼리를 보내지 않는다.
        then(sessionRepository).should(never()).deleteAllByIdIn(any());
    }

    @Test
    @DisplayName("선불 · 입금 전: 이번 사이클 청구를 6 × 45,000원으로 바꾸고(SYSTEM 조정) 돌려 드릴 금액은 없다")
    void 선불_입금_전() {
        // given
        TutoringPolicy policy = givenPolicy(PaymentTiming.PREPAID, 6);
        Invoice invoice = givenPrepaidInvoice(policy, 0);

        // when
        TutoringEndResponse response = service.end(TEACHER_ID, TUTORING_ID, false);

        // then
        assertThat(invoice.getAmount()).isEqualTo(270_000);
        assertThat(invoice.getAdjustments()).singleElement().satisfies(adjustment -> {
            assertThat(adjustment.getAdjustedBy()).isEqualTo(AdjustedBy.SYSTEM);
            assertThat(adjustment.getReason()).isEqualTo("수업 종료 · 진행한 6회만 청구");
        });
        then(invoiceRepository).should(never()).save(any());
        assertThat(response.settlement().invoice()).isEqualTo(
                new TutoringEndResponse.InvoiceItem(510L, invoice.displayName(), 270_000));
        assertThat(response.settlement().refundableAmount()).isZero();
    }

    @Test
    @DisplayName("선불 · 이미 입금: 청구는 그대로 두고 남은 2회 × 45,000원을 돌려 드릴 금액으로 남긴다")
    void 선불_입금_후() {
        // given
        TutoringPolicy policy = givenPolicy(PaymentTiming.PREPAID, 6);
        Invoice invoice = givenPrepaidInvoice(policy, 360_000);

        // when
        TutoringEndResponse response = service.end(TEACHER_ID, TUTORING_ID, true);

        // then
        assertThat(invoice.getAmount()).isEqualTo(360_000);
        assertThat(invoice.getRefundableAmount()).isEqualTo(90_000);
        assertThat(response.settlement().refundableAmount()).isEqualTo(90_000);
        assertThat(response.settlement().reportId()).isEqualTo(430L);
    }

    @Test
    @DisplayName("선불 · 일부 입금(120,000원)이고 6회 진행분(270,000원)보다 적으면 청구액을 270,000원으로 바꾸고 돌려 드릴 금액은 없다")
    void 선불_일부_입금_덜_받음() {
        // given
        TutoringPolicy policy = givenPolicy(PaymentTiming.PREPAID, 6);
        Invoice invoice = givenPrepaidInvoice(policy, 120_000);

        // when
        TutoringEndResponse response = service.end(TEACHER_ID, TUTORING_ID, false);

        // then
        assertThat(invoice.getAmount()).isEqualTo(270_000);
        assertThat(invoice.getRefundableAmount()).isNull();
        assertThat(response.settlement().refundableAmount()).isZero();
    }

    @Test
    @DisplayName("선불 · 일부 입금(300,000원)이 6회 진행분보다 많으면 청구를 받은 돈으로 마감하고 30,000원을 돌려 드린다")
    void 선불_일부_입금_더_받음() {
        // given
        TutoringPolicy policy = givenPolicy(PaymentTiming.PREPAID, 6);
        Invoice invoice = givenPrepaidInvoice(policy, 300_000);

        // when
        TutoringEndResponse response = service.end(TEACHER_ID, TUTORING_ID, false);

        // then
        assertThat(invoice.getAmount()).isEqualTo(300_000);
        assertThat(invoice.getStatus()).isEqualTo(InvoiceStatus.PAID);
        assertThat(invoice.getRefundableAmount()).isEqualTo(30_000);
        assertThat(response.settlement().refundableAmount()).isEqualTo(30_000);
    }

    @Test
    @DisplayName("선불 · 한 번도 수업하지 않고 입금 전이면 이번 사이클 청구를 취소한다")
    void 선불_0회_입금_전() {
        // given
        TutoringPolicy policy = givenPolicy(PaymentTiming.PREPAID, 0);
        Invoice invoice = givenPrepaidInvoice(policy, 0);

        // when
        TutoringEndResponse response = service.end(TEACHER_ID, TUTORING_ID, true);

        // then
        assertThat(invoice.getStatus()).isEqualTo(InvoiceStatus.CANCELED);
        assertThat(response.settlement()).isNull();
    }

    @Test
    @DisplayName("이미 종료한 과외는 TUTORING409_2, 남의 과외는 TUTORING404_2")
    void 종료_남의_과외() {
        // given
        tutoring.end(NOW.minusDays(1));

        // when & then
        assertThatThrownBy(() -> service.end(TEACHER_ID, TUTORING_ID, true))
                .extracting("errorCode").isEqualTo(TutoringErrorCode.TUTORING_ENDED);
        assertThatThrownBy(() -> service.end(2L, TUTORING_ID, true))
                .extracting("errorCode").isEqualTo(TutoringErrorCode.TUTORING_NOT_FOUND);
    }
}
