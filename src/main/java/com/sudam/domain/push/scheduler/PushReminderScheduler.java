package com.sudam.domain.push.scheduler;

import com.sudam.domain.invoice.entity.Invoice;
import com.sudam.domain.invoice.enums.InvoiceStatus;
import com.sudam.domain.invoice.repository.InvoiceRepository;
import com.sudam.domain.invoice.service.InvoiceService;
import com.sudam.domain.push.service.PushNotificationService;
import com.sudam.domain.report.enums.ReportStatus;
import com.sudam.domain.report.repository.SettlementReportRepository;
import com.sudam.domain.session.enums.SessionStatus;
import com.sudam.domain.session.service.CycleTimeline;
import com.sudam.domain.session.service.LessonCalendar;
import com.sudam.domain.session.service.LessonSlot;
import com.sudam.domain.tutoring.entity.Tutoring;
import com.sudam.domain.tutoring.enums.TutoringStatus;
import com.sudam.domain.tutoring.repository.TutoringRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 선생님 스케줄 알림 (#163). 발송 기록 테이블이 없어 시간 창으로 중복을 막는다.
 * 그래서 실행 시각에 서버가 꺼져 있으면 그 창의 알림은 놓치고, 서버가 여러 대면 중복으로 보낸다 (지금은 1대 기준).
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class PushReminderScheduler {

    private static final int RECORD_WINDOW_MINUTES = 5;

    private final TutoringRepository tutoringRepository;
    private final InvoiceRepository invoiceRepository;
    private final InvoiceService invoiceService;
    private final SettlementReportRepository settlementReportRepository;
    private final LessonCalendar lessonCalendar;
    private final PushNotificationService pushNotificationService;
    private final Clock clock;

    /***
     * 함수 기능: 직전 5분 (from, to]에 끝난 미기록 수업마다 기록 알림을 보낸다 (Figma S22 '기록 알림').
     *          창이 겹치지 않아 서버가 계속 떠 있으면 수업마다 한 번만 간다.
     */
    @Scheduled(cron = "0 */5 * * * *", zone = "Asia/Seoul")
    public void sendRecordReminders() {
        // 실행이 몇 밀리초 늦어도 창이 밀리지 않게 분 단위로 자른다.
        LocalDateTime to = LocalDateTime.now(clock).truncatedTo(ChronoUnit.MINUTES);
        LocalDateTime from = to.minusMinutes(RECORD_WINDOW_MINUTES);

        // 진행 중 과외를 모두 조화한다. 없으면 바로 끝.
        List<Tutoring> tutorings = tutoringRepository.findAllByStatusAndDeletedAtIsNull(TutoringStatus.ACTIVE);
        if (tutorings.isEmpty()) {
            return;
        }
        Map<Long, Tutoring> tutoringById = tutorings.stream()
                .collect(Collectors.toMap(Tutoring::getId, Function.identity()));
        // timelines(tutorings, to 날짜)로 과외별 사이클 타임라인을 만든다.
        Map<Long, CycleTimeline> timelines = lessonCalendar.timelines(tutorings, to.toLocalDate());

        // 00:00 실행이면 창이 (23:55, 00:00]이라 전날부터 조회한다.
        lessonCalendar.lessonsOf(tutorings, from.toLocalDate(), to.toLocalDate()).stream()
                // SCHEDULED(기록, 휴강 전)이고 종료 시각이 있는 회차만
                .filter(slot -> slot.status() == SessionStatus.SCHEDULED && slot.endTime() != null)
                // 종료 시각이 (from, to] 안인 회차만 골라 sendRecordReminder로 넘긴다.
                .filter(slot -> endsWithin(slot, from, to))
                .forEach(slot -> {
                    // 한 건이 실패해도 같은 창의 다른 선생님 알림은 보낸다.
                    try {
                        sendRecordReminder(slot, tutoringById.get(slot.tutoringId()), timelines.get(slot.tutoringId()));
                    } catch (RuntimeException e) {
                        log.warn("[기록 알림 실패] tutoringId={}, date={}", slot.tutoringId(), slot.date(), e);
                    }
                });
    }

    // 끝난 미기록 회차의 N회차를 기록 화면과 같은 계산으로 구해 그 과외 선생님께 기록 알림을 보낸다.
    private void sendRecordReminder(LessonSlot slot, Tutoring tutoring, CycleTimeline timeline) {
        // N회차를 구한다.
        Integer noInCycle = timeline.cycleOf(slot).noInCycle();
        // 미인정 휴강만 null이라 SCHEDULED에서는 나오지 않지만, 번호 없는 문구를 보내지 않으려고 거른다.
        if (noInCycle == null) {
            return;
        }
        pushNotificationService.recordReminder(tutoring.getTeacher().getId(), tutoring.getStudentName(), noInCycle);
    }

    // 매일 09:00, 내일 수업이 있는 과외의 미입금 청구마다 알림을 보내고 청구에 보낸 시각을 남긴다 (Figma T-17 ④, 청구당 1회).
    @Scheduled(cron = "0 0 9 * * *", zone = "Asia/Seoul")
    public void sendUnpaidReminders() {
        // 대상 청구를 조회한다. 없으면 끝.
        List<Invoice> invoices = invoiceRepository.findUnpaidReminderTargets(
                InvoiceStatus.PENDING, TutoringStatus.ACTIVE, ReportStatus.SENT);
        if (invoices.isEmpty()) {
            return;
        }
        LocalDate tomorrow = LocalDate.now(clock).plusDays(1);
        List<Tutoring> tutorings = invoices.stream().map(Invoice::getTutoring).distinct().toList();
        // 내일 휴강이 아닌 회차가 있는 과외만 보낸다.
        Set<Long> hasLessonTomorrow = lessonCalendar.lessonsOf(tutorings, tomorrow, tomorrow).stream()
                .filter(slot -> slot.status() != SessionStatus.CANCELED)
                .map(LessonSlot::tutoringId)
                .collect(Collectors.toSet());

        // 과외의 청구마다 unpaidReminder(선생님 ID, 학생 이름, invoice.displayName())로 보낸다.
        invoices.stream()
                .filter(invoice -> hasLessonTomorrow.contains(invoice.getTutoring().getId()))
                .forEach(invoice -> {
                    try {
                        sendUnpaidReminder(invoice);
                    } catch (RuntimeException e) {
                        log.warn("[미입금 알림 실패] invoiceId={}", invoice.getId(), e);
                    }
                });
    }

    // 청구당 1회라 실제로 간 경우에만 기록한다. 토큰 · FCM 키가 없거나 발송이 모두 실패하면 다음 날 다시 시도한다.
    private void sendUnpaidReminder(Invoice invoice) {
        Tutoring tutoring = invoice.getTutoring();
        boolean delivered = pushNotificationService.unpaidReminder(tutoring.getTeacher().getId(),
                tutoring.getStudentName(), invoice.displayName());
        if (delivered) {
            // 보낸 뒤 기록한다. 기록이 실패하면 다음 날 다시 갈 수 있다.
            invoiceService.markReminderSent(invoice.getId());
        }
    }

    // 매일 09:00, 이틀 전에 만들고 아직 보내지 않은 정산 리포트마다 재알림을 보낸다 (Figma T-13, 생성 날짜 창이라 1회).
    @Scheduled(cron = "0 0 9 * * *", zone = "Asia/Seoul")
    public void sendReportUnsentReminders() {
        LocalDate createdOn = LocalDate.now(clock).minusDays(2);
        settlementReportRepository.findCreatedBetween(ReportStatus.GENERATED,
                        createdOn.atStartOfDay(), createdOn.plusDays(1).atStartOfDay())
                .forEach(report -> {
                    try {
                        pushNotificationService.reportUnsent(report.getTutoring().getTeacher().getId(),
                                report.getId(), report.getTutoring().getStudentName());
                    } catch (RuntimeException e) {
                        log.warn("[리포트 재알림 실패] reportId={}", report.getId(), e);
                    }
                });
    }

    private static boolean endsWithin(LessonSlot slot, LocalDateTime from, LocalDateTime to) {
        LocalDateTime endsAt = slot.date().atTime(slot.endTime());
        return endsAt.isAfter(from) && !endsAt.isAfter(to);
    }
}
