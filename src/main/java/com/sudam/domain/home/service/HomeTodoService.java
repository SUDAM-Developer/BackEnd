package com.sudam.domain.home.service;

import com.sudam.domain.home.dto.response.HomeTodoResponse;
import com.sudam.domain.invoice.enums.InvoiceStatus;
import com.sudam.domain.invoice.repository.InvoiceRepository;
import com.sudam.domain.report.enums.ReportStatus;
import com.sudam.domain.report.repository.SettlementReportRepository;
import com.sudam.domain.session.enums.SessionStatus;
import com.sudam.domain.session.enums.SessionType;
import com.sudam.domain.session.service.LessonCalendar;
import com.sudam.domain.session.service.LessonSlot;
import com.sudam.domain.share.enums.ShareStatus;
import com.sudam.domain.share.repository.LinkShareRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.util.Set;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class HomeTodoService {

    // 미기록 수업을 세는 기간. 오늘을 포함해 7일이다.
    private static final int UNRECORDED_DAYS = 7;
    // 미입금으로 세는 상태. 수입 탭 unpaidCount와 같다.
    private static final Set<InvoiceStatus> UNPAID_STATUSES =
            Set.of(InvoiceStatus.PENDING, InvoiceStatus.PARTIAL, InvoiceStatus.CONFIRM_REQUESTED);

    private final LessonCalendar lessonCalendar;
    private final LinkShareRepository linkShareRepository;
    private final SettlementReportRepository settlementReportRepository;
    private final InvoiceRepository invoiceRepository;
    private final Clock clock;

    /***
     * 함수 기능: 홈 할 일 4줄의 건수와, '안 보낸 카톡'을 누르면 열 가장 오래된 공유를 돌려준다.
     * @param teacherId 선생님 ID (= users.id)
     * @return 할 일 건수
     */
    public HomeTodoResponse findTodos(Long teacherId) {
        LocalDate today = LocalDate.now(clock);

        // 미기록 회차를 센다.
        long unrecorded = lessonCalendar.teacherLessons(teacherId, today.minusDays(UNRECORDED_DAYS - 1), today)
                .stream()
                .filter(HomeTodoService::isUnrecorded)
                .count();

        // 가장 오래된 공유 미발송 건을 찾는다.
        HomeTodoResponse.UnsentShare oldest = linkShareRepository
                .findFirstByTeacherIdAndStatusOrderByRequestedAtAsc(teacherId, ShareStatus.REQUESTED)
                .map(HomeTodoResponse.UnsentShare::from)
                .orElse(null);

        return HomeTodoResponse.builder()
                .unrecordedSessionCount(unrecorded)
                .unsentShareCount(linkShareRepository.countByTeacherIdAndStatus(teacherId, ShareStatus.REQUESTED))
                .oldestUnsentShare(oldest)
                .reportToSendCount(settlementReportRepository.countOfTeacherByStatus(teacherId, ReportStatus.GENERATED))
                .unpaidInvoiceCount(invoiceRepository.findAllOfTeacherByStatusIn(teacherId, UNPAID_STATUSES).size())
                .build();
    }

    // 일정 탭 [기록하기](ScheduleService.actionOf)와 같은 기준: 기록 · 휴강하지 않은 정규 회차. 보강은 세지 않는다.
    // 기록하면 회차가 COMPLETED가 되므로 기록 테이블을 따로 확인하지 않는다.
    private static boolean isUnrecorded(LessonSlot slot) {
        return slot.status() == SessionStatus.SCHEDULED && slot.sessionType() == SessionType.REGULAR;
    }
}
