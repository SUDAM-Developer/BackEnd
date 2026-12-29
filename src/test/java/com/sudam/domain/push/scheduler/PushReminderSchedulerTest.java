package com.sudam.domain.push.scheduler;

import com.sudam.domain.invoice.entity.Invoice;
import com.sudam.domain.invoice.enums.InvoiceStatus;
import com.sudam.domain.invoice.repository.InvoiceRepository;
import com.sudam.domain.invoice.service.InvoiceService;
import com.sudam.domain.payment.PaymentFixtures;
import com.sudam.domain.push.service.PushNotificationService;
import com.sudam.domain.report.entity.SettlementReport;
import com.sudam.domain.report.enums.ReportStatus;
import com.sudam.domain.report.repository.SettlementReportRepository;
import com.sudam.domain.session.enums.SessionStatus;
import com.sudam.domain.session.enums.SessionType;
import com.sudam.domain.session.service.CycleTimeline;
import com.sudam.domain.session.service.LessonCalendar;
import com.sudam.domain.session.service.LessonSlot;
import com.sudam.domain.session.service.SlotCycle;
import com.sudam.domain.tutoring.entity.Tutoring;
import com.sudam.domain.user.enums.Subject;
import com.sudam.domain.tutoring.enums.TutoringStatus;
import com.sudam.domain.tutoring.repository.TutoringRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;

@ExtendWith(MockitoExtension.class)
@DisplayName("PushReminderScheduler 스케줄 알림")
class PushReminderSchedulerTest {

    private static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");
    private static final Long TEACHER_ID = 1L;
    private static final Long TUTORING_ID = 10L;
    private static final LocalDate TODAY = LocalDate.of(2026, 12, 17);

    @Mock private TutoringRepository tutoringRepository;
    @Mock private InvoiceRepository invoiceRepository;
    @Mock private InvoiceService invoiceService;
    @Mock private SettlementReportRepository settlementReportRepository;
    @Mock private LessonCalendar lessonCalendar;
    @Mock private PushNotificationService pushNotificationService;

    private final Tutoring tutoring = tutoring();

    private PushReminderScheduler schedulerAt(LocalDateTime now) {
        return new PushReminderScheduler(tutoringRepository, invoiceRepository, invoiceService,
                settlementReportRepository, lessonCalendar, pushNotificationService,
                Clock.fixed(now.atZone(SEOUL).toInstant(), SEOUL));
    }

    @Nested
    @DisplayName("기록 알림 (5분마다)")
    class RecordReminder {

        private final CycleTimeline timeline = mock(CycleTimeline.class);

        private void givenLessons(LocalDate from, LocalDate to, LessonSlot... slots) {
            given(tutoringRepository.findAllByStatusAndDeletedAtIsNull(TutoringStatus.ACTIVE))
                    .willReturn(List.of(tutoring));
            given(lessonCalendar.timelines(List.of(tutoring), to)).willReturn(Map.of(TUTORING_ID, timeline));
            given(lessonCalendar.lessonsOf(List.of(tutoring), from, to)).willReturn(List.of(slots));
        }

        @Test
        @DisplayName("15:05 실행이면 (15:00, 15:05]에 끝난 미기록 수업에만 보낸다")
        void 창_안의_미기록_수업() {
            // given
            LessonSlot endsAt1505 = slot(TODAY, LocalTime.of(15, 5), SessionStatus.SCHEDULED);
            LessonSlot endsAt1500 = slot(TODAY, LocalTime.of(15, 0), SessionStatus.SCHEDULED);
            LessonSlot recorded = slot(TODAY, LocalTime.of(15, 3), SessionStatus.COMPLETED);
            givenLessons(TODAY, TODAY, endsAt1505, endsAt1500, recorded);
            given(timeline.cycleOf(endsAt1505)).willReturn(new SlotCycle(1, 3, 2, 8, false, true));

            // when
            schedulerAt(TODAY.atTime(15, 5, 0, 300_000_000)).sendRecordReminders();

            // then
            then(pushNotificationService).should().recordReminder(TEACHER_ID, "윤서아", 3);
            then(pushNotificationService).shouldHaveNoMoreInteractions();
        }

        @Test
        @DisplayName("00:00 실행이면 전날부터 조회해 23:55 이후 끝난 수업에 보낸다")
        void 자정_창() {
            // given
            LocalDate yesterday = TODAY.minusDays(1);
            LessonSlot endsAt2358 = slot(yesterday, LocalTime.of(23, 58), SessionStatus.SCHEDULED);
            givenLessons(yesterday, TODAY, endsAt2358);
            given(timeline.cycleOf(endsAt2358)).willReturn(new SlotCycle(1, 5, 4, 8, false, true));

            // when
            schedulerAt(TODAY.atStartOfDay()).sendRecordReminders();

            // then
            then(pushNotificationService).should().recordReminder(TEACHER_ID, "윤서아", 5);
        }
    }

    @Nested
    @DisplayName("미입금 알림 (09:00)")
    class UnpaidReminder {

        private final Invoice invoice = mock(Invoice.class);

        private void givenInvoice() {
            given(invoice.getTutoring()).willReturn(tutoring);
            given(invoiceRepository.findUnpaidReminderTargets(InvoiceStatus.PENDING, TutoringStatus.ACTIVE,
                    ReportStatus.SENT)).willReturn(List.of(invoice));
        }

        @Test
        @DisplayName("내일 수업이 있으면 청구 이름으로 보내고 보낸 시각을 기록한다")
        void 내일_수업_있음() {
            // given
            givenInvoice();
            given(invoice.getId()).willReturn(300L);
            given(invoice.displayName()).willReturn("이번 8회차");
            givenLessonTomorrow();
            given(pushNotificationService.unpaidReminder(TEACHER_ID, "윤서아", "이번 8회차")).willReturn(true);

            // when
            schedulerAt(TODAY.atTime(9, 0)).sendUnpaidReminders();

            // then
            then(invoiceService).should().markReminderSent(300L);
        }

        @Test
        @DisplayName("실제로 보내지 못하면(토큰 · FCM 키 없음, 발송 실패) 기록하지 않아 다음 날 다시 보낸다")
        void 못_보냄() {
            // given
            givenInvoice();
            given(invoice.displayName()).willReturn("이번 8회차");
            givenLessonTomorrow();
            given(pushNotificationService.unpaidReminder(TEACHER_ID, "윤서아", "이번 8회차")).willReturn(false);

            // when
            schedulerAt(TODAY.atTime(9, 0)).sendUnpaidReminders();

            // then
            then(invoiceService).should(never()).markReminderSent(any());
        }

        @Test
        @DisplayName("한 청구에서 예외가 나도 다음 청구는 보내고 기록한다")
        void 한_건_실패() {
            // given
            Invoice next = mock(Invoice.class);
            given(invoice.getTutoring()).willReturn(tutoring);
            given(next.getTutoring()).willReturn(tutoring);
            given(invoiceRepository.findUnpaidReminderTargets(InvoiceStatus.PENDING, TutoringStatus.ACTIVE,
                    ReportStatus.SENT)).willReturn(List.of(invoice, next));
            given(invoice.displayName()).willReturn("지난 8회차");
            given(next.getId()).willReturn(301L);
            given(next.displayName()).willReturn("이번 8회차");
            givenLessonTomorrow();
            given(pushNotificationService.unpaidReminder(TEACHER_ID, "윤서아", "지난 8회차"))
                    .willThrow(new IllegalStateException("boom"));
            given(pushNotificationService.unpaidReminder(TEACHER_ID, "윤서아", "이번 8회차")).willReturn(true);

            // when
            schedulerAt(TODAY.atTime(9, 0)).sendUnpaidReminders();

            // then
            then(invoiceService).should().markReminderSent(301L);
            then(invoiceService).should(never()).markReminderSent(300L);
        }

        private void givenLessonTomorrow() {
            LocalDate tomorrow = TODAY.plusDays(1);
            given(lessonCalendar.lessonsOf(List.of(tutoring), tomorrow, tomorrow))
                    .willReturn(List.of(slot(tomorrow, LocalTime.of(19, 0), SessionStatus.SCHEDULED)));
        }

        @Test
        @DisplayName("내일 수업이 휴강뿐이면 보내지도 기록하지도 않는다")
        void 내일_휴강() {
            // given
            givenInvoice();
            LocalDate tomorrow = TODAY.plusDays(1);
            given(lessonCalendar.lessonsOf(List.of(tutoring), tomorrow, tomorrow))
                    .willReturn(List.of(slot(tomorrow, LocalTime.of(19, 0), SessionStatus.CANCELED)));

            // when
            schedulerAt(TODAY.atTime(9, 0)).sendUnpaidReminders();

            // then
            then(pushNotificationService).should(never()).unpaidReminder(any(), any(), any());
            then(invoiceService).should(never()).markReminderSent(any());
        }
    }

    @Test
    @DisplayName("리포트 재알림은 이틀 전 하루 동안 만든 발송 전 리포트에 보낸다")
    void 리포트_재알림() {
        // given
        SettlementReport report = mock(SettlementReport.class);
        given(report.getTutoring()).willReturn(tutoring);
        given(report.getId()).willReturn(21L);
        LocalDate createdOn = TODAY.minusDays(2);
        given(settlementReportRepository.findCreatedBetween(ReportStatus.GENERATED,
                createdOn.atStartOfDay(), createdOn.plusDays(1).atStartOfDay())).willReturn(List.of(report));

        // when
        schedulerAt(TODAY.atTime(9, 0)).sendReportUnsentReminders();

        // then
        then(pushNotificationService).should().reportUnsent(TEACHER_ID, 21L, "윤서아");
    }

    private static LessonSlot slot(LocalDate date, LocalTime endTime, SessionStatus status) {
        return new LessonSlot(TUTORING_ID, null, 1L, date, date, endTime.minusHours(1), endTime,
                SessionType.REGULAR, status, null, null, false);
    }

    private static Tutoring tutoring() {
        Tutoring tutoring = Tutoring.builder().teacher(PaymentFixtures.teacher(TEACHER_ID, "한서윤"))
                .subjects(List.of(Subject.ENGLISH)).studentName("윤서아").gradeLevel(9).gradeSchoolYear(2026).build();
        ReflectionTestUtils.setField(tutoring, "id", TUTORING_ID);
        return tutoring;
    }
}
