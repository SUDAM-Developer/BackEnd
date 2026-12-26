package com.sudam.domain.home.service;

import com.sudam.domain.home.dto.response.HomeTodoResponse;
import com.sudam.domain.invoice.enums.InvoiceStatus;
import com.sudam.domain.invoice.repository.InvoiceRepository;
import com.sudam.domain.makeup.entity.MakeupRequest;
import com.sudam.domain.makeup.repository.MakeupRequestRepository;
import com.sudam.domain.report.enums.ReportStatus;
import com.sudam.domain.report.repository.SettlementReportRepository;
import com.sudam.domain.session.enums.SessionStatus;
import com.sudam.domain.session.enums.SessionType;
import com.sudam.domain.session.service.LessonCalendar;
import com.sudam.domain.session.service.LessonSlot;
import com.sudam.domain.share.enums.ShareStatus;
import com.sudam.domain.share.repository.LinkShareRepository;
import com.sudam.domain.share.repository.MakeupShareSentAt;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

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
    private final MakeupRequestRepository makeupRequestRepository;
    private final Clock clock;

    /***
     * 함수 기능: 홈 할 일 5줄의 건수와, '안 보낸 카톡' · '보강 답변 확인'을 누르면 열 가장 오래된 건을 돌려준다.
     * @param teacherId 선생님 ID (= users.id)
     * @return 할 일 건수
     */
    public HomeTodoResponse findTodos(Long teacherId) {
        LocalDateTime now = LocalDateTime.now(clock);
        LocalDate today = now.toLocalDate();

        // 미기록 회차를 센다. 오늘 수업은 끝난 뒤부터 센다 (00시에 오늘 저녁 수업이 잡히던 문제).
        long unrecorded = lessonCalendar.teacherLessons(teacherId, today.minusDays(UNRECORDED_DAYS - 1), today)
                .stream()
                .filter(slot -> isUnrecorded(slot) && hasEnded(slot, now))
                .count();

        // 가장 오래된 공유 미발송 건을 찾는다.
        HomeTodoResponse.UnsentShare oldest = linkShareRepository
                .findFirstByTeacherIdAndStatusOrderByRequestedAtAsc(teacherId, ShareStatus.REQUESTED)
                .map(HomeTodoResponse.UnsentShare::from)
                .orElse(null);

        // 보강 답변 확인: 선생님이 후보를 다시 보낼 보강 요청. 가장 오래된 건은 지금 후보를 보낸 시각 기준이다.
        List<MakeupRequest> makeupReplies = makeupRepliesToCheck(teacherId, now);
        HomeTodoResponse.MakeupReply oldestMakeupReply = makeupReplies.stream()
                .min(Comparator.comparing(MakeupRequest::getCandidatesSentAt).thenComparing(MakeupRequest::getId))
                .map(HomeTodoResponse.MakeupReply::from)
                .orElse(null);

        return HomeTodoResponse.builder()
                .unrecordedSessionCount(unrecorded)
                .unsentShareCount(linkShareRepository.countByTeacherIdAndStatus(teacherId, ShareStatus.REQUESTED))
                .oldestUnsentShare(oldest)
                .reportToSendCount(settlementReportRepository.countOfTeacherByStatus(teacherId, ReportStatus.GENERATED))
                .unpaidInvoiceCount(invoiceRepository.findAllOfTeacherByStatusIn(teacherId, UNPAID_STATUSES).size())
                .makeupReplyCount(makeupReplies.size())
                .oldestMakeupReply(oldestMakeupReply)
                .build();
    }

    // 진행 중 요청과 요청별 마지막 보강 카톡 시각을 한 번씩 모아, 엔티티 판단(needsReplyCheckAt)으로 거른다.
    private List<MakeupRequest> makeupRepliesToCheck(Long teacherId, LocalDateTime now) {
        List<MakeupRequest> open = makeupRequestRepository.findOpenOfTeacher(teacherId);
        if (open.isEmpty()) {
            return List.of();
        }
        Map<Long, LocalDateTime> lastSharedAt = linkShareRepository
                .findLastMakeupSentAt(open.stream().map(MakeupRequest::getId).toList()).stream()
                .collect(Collectors.toMap(MakeupShareSentAt::makeupRequestId, MakeupShareSentAt::sentAt));
        return open.stream()
                .filter(request -> request.needsReplyCheckAt(now, lastSharedAt.get(request.getId())))
                .toList();
    }

    // 일정 탭 [기록하기](ScheduleService.actionOf)와 같은 기준: 기록 · 휴강하지 않은 정규 회차. 보강은 세지 않는다.
    // 기록하면 회차가 COMPLETED가 되므로 기록 테이블을 따로 확인하지 않는다.
    private static boolean isUnrecorded(LessonSlot slot) {
        return slot.status() == SessionStatus.SCHEDULED && slot.sessionType() == SessionType.REGULAR;
    }

    // 지난 날짜거나, 오늘이면 끝 시각이 지났다.
    private static boolean hasEnded(LessonSlot slot, LocalDateTime now) {
        return slot.date().isBefore(now.toLocalDate())
                || (slot.endTime() != null && !slot.endTime().isAfter(now.toLocalTime()));
    }
}
