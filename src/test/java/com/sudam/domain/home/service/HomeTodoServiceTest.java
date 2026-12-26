package com.sudam.domain.home.service;

import com.sudam.domain.home.dto.response.HomeTodoResponse;
import com.sudam.domain.invoice.entity.Invoice;
import com.sudam.domain.invoice.enums.InvoiceStatus;
import com.sudam.domain.invoice.repository.InvoiceRepository;
import com.sudam.domain.makeup.entity.MakeupCandidate;
import com.sudam.domain.makeup.entity.MakeupRequest;
import com.sudam.domain.makeup.repository.MakeupRequestRepository;
import com.sudam.domain.participant.entity.Participant;
import com.sudam.domain.report.enums.ReportStatus;
import com.sudam.domain.report.repository.SettlementReportRepository;
import com.sudam.domain.session.entity.Session;
import com.sudam.domain.session.enums.CancelReason;
import com.sudam.domain.session.enums.SessionStatus;
import com.sudam.domain.session.enums.SessionType;
import com.sudam.domain.session.service.LessonCalendar;
import com.sudam.domain.session.service.LessonSlot;
import com.sudam.domain.share.entity.LinkShare;
import com.sudam.domain.share.enums.ShareKind;
import com.sudam.domain.share.enums.ShareStatus;
import com.sudam.domain.share.repository.LinkShareRepository;
import com.sudam.domain.share.repository.MakeupShareSentAt;
import com.sudam.domain.tutoring.entity.Tutoring;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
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
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;

@ExtendWith(MockitoExtension.class)
@DisplayName("HomeTodoService 홈 할 일")
class HomeTodoServiceTest {

    private static final Long TEACHER_ID = 3L;
    private static final Long TUTORING_ID = 31L;
    private static final Long SCHEDULE_ID = 7L;
    private static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");
    // 2026-11-11은 수요일이다.
    private static final LocalDate TODAY = LocalDate.of(2026, 11, 11);
    private static final LocalDate SIX_DAYS_AGO = TODAY.minusDays(6);
    private static final LocalDateTime NOW = TODAY.atTime(9, 0);
    private static final Set<InvoiceStatus> UNPAID =
            Set.of(InvoiceStatus.PENDING, InvoiceStatus.PARTIAL, InvoiceStatus.CONFIRM_REQUESTED);

    @Mock private LessonCalendar lessonCalendar;
    @Mock private LinkShareRepository linkShareRepository;
    @Mock private SettlementReportRepository settlementReportRepository;
    @Mock private InvoiceRepository invoiceRepository;
    @Mock private MakeupRequestRepository makeupRequestRepository;

    private HomeTodoService homeTodoService;

    @BeforeEach
    void setUp() {
        Clock clock = Clock.fixed(TODAY.atTime(9, 0).atZone(SEOUL).toInstant(), SEOUL);
        homeTodoService = new HomeTodoService(lessonCalendar, linkShareRepository, settlementReportRepository,
                invoiceRepository, makeupRequestRepository, clock);
    }

    @Test
    @DisplayName("미기록 수업은 6일 전부터 오늘까지의 회차로 센다")
    void 미기록_조회_범위() {
        // when
        homeTodoService.findTodos(TEACHER_ID);

        // then
        then(lessonCalendar).should().teacherLessons(TEACHER_ID, SIX_DAYS_AGO, TODAY);
    }

    @Test
    @DisplayName("미기록 수업은 기록 · 휴강하지 않은 정규 회차만 세고 보강은 세지 않는다")
    void 미기록_기준() {
        // given
        given(lessonCalendar.teacherLessons(TEACHER_ID, SIX_DAYS_AGO, TODAY)).willReturn(List.of(
                planned(TODAY.minusDays(2)),
                stored(101L, TODAY.minusDays(3), SessionType.REGULAR, SessionStatus.SCHEDULED), // 시간을 바꾼 정규 회차
                stored(102L, TODAY.minusDays(5), SessionType.REGULAR, SessionStatus.COMPLETED),
                stored(103L, TODAY.minusDays(4), SessionType.REGULAR, SessionStatus.CANCELED),
                stored(104L, TODAY.minusDays(1), SessionType.MAKEUP, SessionStatus.SCHEDULED)));

        // when
        HomeTodoResponse response = homeTodoService.findTodos(TEACHER_ID);

        // then
        assertThat(response.unrecordedSessionCount()).isEqualTo(2);
    }

    @Test
    @DisplayName("오늘 수업은 끝 시각이 지난 것만 미기록으로 센다 (09시에 오늘 18시 수업은 세지 않는다)")
    void 오늘_수업은_끝난_뒤부터() {
        // given
        LessonSlot ended = new LessonSlot(TUTORING_ID, null, SCHEDULE_ID, TODAY, TODAY, LocalTime.of(7, 0),
                LocalTime.of(8, 30), SessionType.REGULAR, SessionStatus.SCHEDULED, null, null, false);
        given(lessonCalendar.teacherLessons(TEACHER_ID, SIX_DAYS_AGO, TODAY))
                .willReturn(List.of(ended, planned(TODAY)));

        // when
        HomeTodoResponse response = homeTodoService.findTodos(TEACHER_ID);

        // then
        assertThat(response.unrecordedSessionCount()).isEqualTo(1);
    }

    @Test
    @DisplayName("안 보낸 카톡 · 발송 대기 리포트 · 미입금 건수와 가장 오래된 안 보낸 카톡을 제자리에 담는다")
    void 건수와_가장_오래된_공유() {
        // given
        LinkShare oldest = unsentShare(501L, ShareKind.LESSON_UPDATE, 88L, 12L);
        given(linkShareRepository.findFirstByTeacherIdAndStatusOrderByRequestedAtAsc(TEACHER_ID, ShareStatus.REQUESTED))
                .willReturn(Optional.of(oldest));
        given(linkShareRepository.countByTeacherIdAndStatus(TEACHER_ID, ShareStatus.REQUESTED)).willReturn(3L);
        given(settlementReportRepository.countOfTeacherByStatus(TEACHER_ID, ReportStatus.GENERATED)).willReturn(1L);
        given(invoiceRepository.findAllOfTeacherByStatusIn(TEACHER_ID, UNPAID))
                .willReturn(List.of(mock(Invoice.class), mock(Invoice.class)));

        // when
        HomeTodoResponse response = homeTodoService.findTodos(TEACHER_ID);

        // then
        assertThat(response.unrecordedSessionCount()).isZero();
        assertThat(response.unsentShareCount()).isEqualTo(3);
        assertThat(response.reportToSendCount()).isEqualTo(1);
        assertThat(response.unpaidInvoiceCount()).isEqualTo(2);
        assertThat(response.oldestUnsentShare())
                .isEqualTo(new HomeTodoResponse.UnsentShare(501L, ShareKind.LESSON_UPDATE, 88L, 12L));
    }

    @Test
    @DisplayName("안 보낸 카톡이 없으면 oldestUnsentShare는 null이다")
    void 안_보낸_카톡_없음() {
        // given
        given(linkShareRepository.findFirstByTeacherIdAndStatusOrderByRequestedAtAsc(TEACHER_ID, ShareStatus.REQUESTED))
                .willReturn(Optional.empty());

        // when
        HomeTodoResponse response = homeTodoService.findTodos(TEACHER_ID);

        // then
        assertThat(response.unsentShareCount()).isZero();
        assertThat(response.oldestUnsentShare()).isNull();
    }

    @Test
    @DisplayName("보강 답변 확인은 다른 날짜 요청 · 후보 모두 지남 · 카톡 48시간 무응답만 세고, 가장 먼저 후보를 보낸 건을 담는다")
    void 보강_답변_확인() {
        // given
        Tutoring tutoring = mock(Tutoring.class);
        given(tutoring.getId()).willReturn(TUTORING_ID);
        MakeupRequest otherDate = makeupRequest(tutoring, 901L, NOW.minusDays(2), TODAY.plusDays(3));
        otherDate.requestOtherDate(NOW.minusDays(1));
        MakeupRequest expired = makeupRequest(tutoring, 902L, NOW.minusDays(3), TODAY.minusDays(1));
        MakeupRequest noReply = makeupRequest(tutoring, 903L, NOW.minusDays(4), TODAY.plusDays(2));
        MakeupRequest waiting = makeupRequest(tutoring, 904L, NOW.minusDays(5), TODAY.plusDays(2));
        given(makeupRequestRepository.findOpenOfTeacher(TEACHER_ID))
                .willReturn(List.of(otherDate, expired, noReply, waiting));
        given(linkShareRepository.findLastMakeupSentAt(List.of(901L, 902L, 903L, 904L))).willReturn(List.of(
                new MakeupShareSentAt(903L, NOW.minusDays(4).plusMinutes(1)),  // 48시간 지남
                new MakeupShareSentAt(904L, NOW.minusHours(10))));               // 아직 기다리는 중

        // when
        HomeTodoResponse response = homeTodoService.findTodos(TEACHER_ID);

        // then
        assertThat(response.makeupReplyCount()).isEqualTo(3);
        assertThat(response.oldestMakeupReply()).isEqualTo(new HomeTodoResponse.MakeupReply(903L, TUTORING_ID));
    }

    @Test
    @DisplayName("진행 중 보강 요청이 없으면 보강 답변 확인은 0건 · null이고 카톡 시각을 조회하지 않는다")
    void 보강_답변_확인_없음() {
        // when
        HomeTodoResponse response = homeTodoService.findTodos(TEACHER_ID);

        // then
        assertThat(response.makeupReplyCount()).isZero();
        assertThat(response.oldestMakeupReply()).isNull();
        then(linkShareRepository).should(never()).findLastMakeupSentAt(any());
    }

    private static LessonSlot planned(LocalDate date) {
        LocalTime start = LocalTime.of(18, 0);
        return new LessonSlot(TUTORING_ID, null, SCHEDULE_ID, date, date, start, start.plusMinutes(90),
                SessionType.REGULAR, SessionStatus.SCHEDULED, null, null, false);
    }

    private static LessonSlot stored(Long sessionId, LocalDate date, SessionType type, SessionStatus status) {
        LocalTime start = LocalTime.of(18, 0);
        Long scheduleId = type == SessionType.REGULAR ? SCHEDULE_ID : null;
        return new LessonSlot(TUTORING_ID, sessionId, scheduleId, scheduleId == null ? null : date, date, start,
                start.plusMinutes(90), type, status, null, null, false);
    }

    // candidateDate 20:00 후보 하나를 sentAt에 보낸 선택 대기(SENT) 보강 요청
    private static MakeupRequest makeupRequest(Tutoring tutoring, Long id, LocalDateTime sentAt,
                                               LocalDate candidateDate) {
        Session canceled = Session.cancelRegular(tutoring, null, null, TODAY.minusDays(7), CancelReason.TEACHER,
                false, sentAt);
        MakeupRequest request = MakeupRequest.send(canceled, List.of(new MakeupCandidate(candidateDate,
                LocalTime.of(20, 0), LocalTime.of(21, 30))), sentAt);
        ReflectionTestUtils.setField(request, "id", id);
        return request;
    }

    private static LinkShare unsentShare(Long shareId, ShareKind kind, Long sourceId, Long participantId) {
        Participant participant = mock(Participant.class);
        given(participant.getId()).willReturn(participantId);
        LinkShare share = mock(LinkShare.class);
        given(share.getId()).willReturn(shareId);
        given(share.getKind()).willReturn(kind);
        given(share.getSourceId()).willReturn(sourceId);
        given(share.getParticipant()).willReturn(participant);
        return share;
    }
}
