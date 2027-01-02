package com.sudam.domain.session.service;

import com.sudam.domain.cycle.entity.Cycle;
import com.sudam.domain.cycle.enums.CycleStatus;
import com.sudam.domain.cycle.repository.CycleRepository;
import com.sudam.domain.participant.entity.Participant;
import com.sudam.domain.participant.enums.ParticipantLabel;
import com.sudam.domain.participant.repository.ParticipantRepository;
import com.sudam.domain.session.dto.response.CancelSessionResponse;
import com.sudam.domain.session.entity.Session;
import com.sudam.domain.session.enums.CancelReason;
import com.sudam.domain.session.enums.SessionStatus;
import com.sudam.domain.session.enums.SessionType;
import com.sudam.domain.session.exception.SessionException;
import com.sudam.domain.session.repository.SessionRepository;
import com.sudam.domain.settlement.dto.SettlementResult;
import com.sudam.domain.settlement.service.SettlementService;
import com.sudam.domain.tutoring.entity.Tutoring;
import com.sudam.domain.tutoring.entity.TutoringPolicy;
import com.sudam.domain.tutoring.entity.TutoringSchedule;
import com.sudam.domain.tutoring.repository.TutoringPolicyRepository;
import com.sudam.domain.tutoring.repository.TutoringRepository;
import com.sudam.domain.tutoring.repository.TutoringScheduleRepository;
import com.sudam.domain.user.entity.TeacherProfile;
import com.sudam.domain.user.entity.User;
import com.sudam.domain.user.enums.Provider;
import com.sudam.domain.user.enums.Subject;
import com.sudam.global.exception.ProjectException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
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
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;

@ExtendWith(MockitoExtension.class)
@DisplayName("SessionCancelService 휴강 저장")
class SessionCancelServiceTest {

    private static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");
    private static final LocalDate TODAY = LocalDate.of(2026, 10, 7);
    private static final LocalDateTime NOW = TODAY.atStartOfDay();
    private static final LocalDate DATE = LocalDate.of(2026, 10, 14);
    private static final Long TEACHER_ID = 1L;
    private static final Long TUTORING_ID = 10L;
    private static final Long SCHEDULE_ID = 31L;
    private static final Long SESSION_ID = 501L;
    private static final LessonRef PLANNED_REF = LessonRef.ofSchedule(SCHEDULE_ID, DATE);

    @Mock private TutoringRepository tutoringRepository;
    @Mock private TutoringScheduleRepository tutoringScheduleRepository;
    @Mock private TutoringPolicyRepository tutoringPolicyRepository;
    @Mock private CycleRepository cycleRepository;
    @Mock private SessionRepository sessionRepository;
    @Mock private ParticipantRepository participantRepository;
    @Mock private LessonCalendar lessonCalendar;
    @Mock private SettlementService settlementService;

    private SessionCancelService sessionCancelService;
    private Tutoring tutoring;
    private TutoringSchedule schedule;
    private CycleTimeline timeline;

    @BeforeEach
    void setUp() {
        Clock clock = Clock.fixed(TODAY.atStartOfDay(SEOUL).toInstant(), SEOUL);
        sessionCancelService = new SessionCancelService(tutoringRepository, tutoringScheduleRepository,
                tutoringPolicyRepository, cycleRepository, sessionRepository, participantRepository,
                lessonCalendar, settlementService, clock);

        TeacherProfile teacher = withId(TeacherProfile.create(
                User.createTeacher(Provider.KAKAO, "kakao-1", "teacher@sudam.app"),
                "한서윤", List.of(Subject.ENGLISH), null), TEACHER_ID);
        tutoring = withId(Tutoring.builder().teacher(teacher).subjects(List.of(Subject.ENGLISH))
                .studentName("윤서아").gradeLevel(9).gradeSchoolYear(2026).build(), TUTORING_ID);
        schedule = withId(TutoringSchedule.builder().tutoring(tutoring).dayOfWeek(3)
                .startTime(LocalTime.of(18, 0)).endTime(LocalTime.of(19, 30))
                .effectiveFrom(LocalDate.of(2026, 9, 1)).build(), SCHEDULE_ID);
        timeline = mock(CycleTimeline.class);
    }

    @Test
    @DisplayName("저장 전 정규 회차를 미인정 휴강하면 사이클 없는 CANCELED 행을 만들고 인정 회차 수는 그대로다")
    void 저장_전_회차_미인정_휴강() {
        // given
        givenLesson(PLANNED_REF, planned());
        givenTimeline(Optional.empty());
        given(tutoringScheduleRepository.getReferenceById(SCHEDULE_ID)).willReturn(schedule);
        given(sessionRepository.save(any(Session.class))).willAnswer(invocation -> withId(invocation.getArgument(0),
                SESSION_ID));
        givenReceivableParent(true);

        // when
        CancelSessionResponse response = sessionCancelService.cancel(TEACHER_ID, TUTORING_ID, PLANNED_REF,
                CancelReason.TEACHER);

        // then
        ArgumentCaptor<Session> saved = ArgumentCaptor.forClass(Session.class);
        then(sessionRepository).should().save(saved.capture());
        Session session = saved.getValue();
        assertThat(session.getStatus()).isEqualTo(SessionStatus.CANCELED);
        assertThat(session.getSessionType()).isEqualTo(SessionType.REGULAR);
        assertThat(session.getCycle()).isNull();
        assertThat(session.getIsRecognized()).isFalse();
        assertThat(session.getCancelReason()).isEqualTo(CancelReason.TEACHER);
        assertThat(session.getCanceledAt()).isEqualTo(NOW);
        assertThat(session.getOriginalDate()).isEqualTo(DATE);
        assertThat(session.getSessionDate()).isEqualTo(DATE);

        assertThat(response).isEqualTo(new CancelSessionResponse(SESSION_ID, CancelReason.TEACHER, false, 3, 8,
                true, SettlementResult.notSettled()));
        then(settlementService).should(never()).settleIfReached(any());
    }

    @Test
    @DisplayName("저장된 예정 회차를 휴강하면 새 행 없이 그 행을 CANCELED로 바꾼다")
    void 저장된_예정_회차_휴강() {
        // given
        LessonRef ref = LessonRef.ofSession(SESSION_ID);
        Session makeup = withId(Session.completeRegular(tutoring, null, schedule, DATE), SESSION_ID);
        ReflectionTestUtils.setField(makeup, "status", SessionStatus.SCHEDULED);
        ReflectionTestUtils.setField(makeup, "isRecognized", null);
        givenLesson(ref, stored(SessionStatus.SCHEDULED));
        givenTimeline(Optional.empty());
        given(sessionRepository.findById(SESSION_ID)).willReturn(Optional.of(makeup));
        givenReceivableParent(true);

        // when
        CancelSessionResponse response = sessionCancelService.cancel(TEACHER_ID, TUTORING_ID, ref,
                CancelReason.HOLIDAY);

        // then
        then(sessionRepository).should(never()).save(any());
        assertThat(makeup.getStatus()).isEqualTo(SessionStatus.CANCELED);
        assertThat(makeup.getIsRecognized()).isFalse();
        assertThat(makeup.getCancelReason()).isEqualTo(CancelReason.HOLIDAY);
        assertThat(makeup.getCanceledAt()).isEqualTo(NOW);
        assertThat(response.sessionId()).isEqualTo(SESSION_ID);
    }

    @Test
    @DisplayName("카톡을 받을 수 있는 학부모가 없으면 미인정 휴강이어도 canRequestMakeup은 false다")
    void 동의_전이면_보강_버튼_없음() {
        // given
        givenPlannedCancel();
        givenReceivableParent(false);

        // when
        CancelSessionResponse response = sessionCancelService.cancel(TEACHER_ID, TUTORING_ID, PLANNED_REF,
                CancelReason.STUDENT_ADVANCE);

        // then
        assertThat(response.canRequestMakeup()).isFalse();
    }

    @Test
    @DisplayName("학생 당일 취소이고 정책이 인정이면 진행 중 사이클에 넣고 정산을 확인하며 보강 버튼은 없다")
    void 인정_휴강() {
        // given
        givenPlannedCancel();
        TutoringPolicy policy = mock(TutoringPolicy.class);
        given(policy.isSameDayCancelRecognized()).willReturn(true);
        given(timeline.currentCycleNo()).willReturn(2);
        given(tutoringPolicyRepository.findAllByTutoringId(TUTORING_ID)).willReturn(List.of(policy));
        Cycle cycle = Cycle.open(tutoring, 2, LocalDateTime.of(2026, 9, 1, 0, 0));
        given(cycleRepository.findByTutoringIdAndStatus(TUTORING_ID, CycleStatus.IN_PROGRESS))
                .willReturn(Optional.of(cycle));
        SettlementResult settled = SettlementResult.settled(88L, 21L, 301L);
        given(settlementService.settleIfReached(TUTORING_ID)).willReturn(settled);

        // when
        CancelSessionResponse response = sessionCancelService.cancel(TEACHER_ID, TUTORING_ID, PLANNED_REF,
                CancelReason.STUDENT_SAME_DAY);

        // then
        ArgumentCaptor<Session> saved = ArgumentCaptor.forClass(Session.class);
        then(sessionRepository).should().save(saved.capture());
        assertThat(saved.getValue().getCycle()).isSameAs(cycle);
        assertThat(saved.getValue().getIsRecognized()).isTrue();
        assertThat(response.isRecognized()).isTrue();
        assertThat(response.recognizedCount()).isEqualTo(4);
        assertThat(response.canRequestMakeup()).isFalse();
        assertThat(response.settlement()).isEqualTo(settled);
        then(participantRepository).shouldHaveNoInteractions();
    }

    @Test
    @DisplayName("학생 당일 취소여도 정책이 미인정이면 미인정 휴강이다")
    void 당일_취소_미인정_정책() {
        // given
        givenPlannedCancel();
        TutoringPolicy policy = mock(TutoringPolicy.class);
        given(tutoringPolicyRepository.findAllByTutoringId(TUTORING_ID)).willReturn(List.of(policy));
        given(timeline.currentCycleNo()).willReturn(2);
        givenReceivableParent(true);

        // when
        CancelSessionResponse response = sessionCancelService.cancel(TEACHER_ID, TUTORING_ID, PLANNED_REF,
                CancelReason.STUDENT_SAME_DAY);

        // then
        assertThat(response.isRecognized()).isFalse();
        assertThat(response.recognizedCount()).isEqualTo(3);
        assertThat(response.canRequestMakeup()).isTrue();
        then(cycleRepository).shouldHaveNoInteractions();
        then(settlementService).shouldHaveNoInteractions();
    }

    @Test
    @DisplayName("다른 선생님의 과외면 RECORD404_1")
    void 남의_과외() {
        // given
        given(tutoringRepository.findById(TUTORING_ID)).willReturn(Optional.of(tutoring));

        // when & then
        assertError(() -> sessionCancelService.cancel(2L, TUTORING_ID, PLANNED_REF, CancelReason.TEACHER),
                "RECORD404_1");
    }

    @Test
    @DisplayName("회차를 찾지 못하면 SESSION404_1")
    void 회차_없음() {
        // given
        given(tutoringRepository.findById(TUTORING_ID)).willReturn(Optional.of(tutoring));
        given(lessonCalendar.findLesson(tutoring, PLANNED_REF)).willReturn(Optional.empty());

        // when & then
        assertError(() -> sessionCancelService.cancel(TEACHER_ID, TUTORING_ID, PLANNED_REF, CancelReason.TEACHER),
                "SESSION404_1");
    }

    @Test
    @DisplayName("이미 기록한 회차면 SESSION409_1")
    void 이미_기록한_회차() {
        // given
        LessonRef ref = LessonRef.ofSession(SESSION_ID);
        givenLesson(ref, stored(SessionStatus.COMPLETED));

        // when & then
        assertError(() -> sessionCancelService.cancel(TEACHER_ID, TUTORING_ID, ref, CancelReason.TEACHER),
                "SESSION409_1");
    }

    @Test
    @DisplayName("이미 휴강한 회차면 SESSION409_2")
    void 이미_휴강한_회차() {
        // given
        LessonRef ref = LessonRef.ofSession(SESSION_ID);
        givenLesson(ref, stored(SessionStatus.CANCELED));

        // when & then
        assertError(() -> sessionCancelService.cancel(TEACHER_ID, TUTORING_ID, ref, CancelReason.TEACHER),
                "SESSION409_2");
    }

    @Test
    @DisplayName("마지막 정산 날짜 이하의 회차면 SESSION409_3")
    void 정산된_날짜() {
        // given
        givenLesson(PLANNED_REF, planned());
        given(lessonCalendar.timelines(List.of(tutoring))).willReturn(Map.of(TUTORING_ID, timeline));
        given(timeline.lastSettledDate()).willReturn(Optional.of(DATE));

        // when & then
        assertError(() -> sessionCancelService.cancel(TEACHER_ID, TUTORING_ID, PLANNED_REF, CancelReason.TEACHER),
                "SESSION409_3");
        then(sessionRepository).shouldHaveNoInteractions();
    }

    // 저장 전 회차를 휴강할 수 있는 상태까지 (정책 · 학부모 조회는 각 테스트에서)
    private void givenPlannedCancel() {
        givenLesson(PLANNED_REF, planned());
        givenTimeline(Optional.empty());
        given(tutoringScheduleRepository.getReferenceById(SCHEDULE_ID)).willReturn(schedule);
        given(sessionRepository.save(any(Session.class))).willAnswer(invocation -> withId(invocation.getArgument(0),
                SESSION_ID));
    }

    private void givenLesson(LessonRef ref, LessonSlot lesson) {
        given(tutoringRepository.findById(TUTORING_ID)).willReturn(Optional.of(tutoring));
        given(lessonCalendar.findLesson(tutoring, ref)).willReturn(Optional.of(lesson));
    }

    // 진행 중 사이클: 인정 3 / 정산 8
    private void givenTimeline(Optional<LocalDate> lastSettledDate) {
        given(lessonCalendar.timelines(List.of(tutoring))).willReturn(Map.of(TUTORING_ID, timeline));
        given(timeline.lastSettledDate()).willReturn(lastSettledDate);
        given(timeline.recognizedCount()).willReturn(3);
        given(timeline.settlementSessionCount()).willReturn(8);
    }

    // 카톡을 받을 수 있는 학부모: 초대 수락 전(PENDING)이고 링크가 있는 어머님. 없으면 빈 목록.
    private void givenReceivableParent(boolean exists) {
        Participant mother = Participant.createParent(tutoring, ParticipantLabel.MOTHER, "01024680525");
        mother.issueLinkToken("tokenA", NOW);
        given(participantRepository.findShareableParents(List.of(TUTORING_ID)))
                .willReturn(exists ? List.of(mother) : List.of());
    }

    private void assertError(Runnable call, String code) {
        assertThatThrownBy(call::run)
                .isInstanceOf(ProjectException.class)
                .extracting(e -> ((ProjectException) e).getErrorCode().getCode())
                .isEqualTo(code);
    }

    private static LessonSlot planned() {
        return new LessonSlot(TUTORING_ID, null, SCHEDULE_ID, DATE, DATE, LocalTime.of(18, 0),
                LocalTime.of(19, 30), SessionType.REGULAR, SessionStatus.SCHEDULED, null, null, false);
    }

    private static LessonSlot stored(SessionStatus status) {
        return new LessonSlot(TUTORING_ID, SESSION_ID, SCHEDULE_ID, DATE, DATE, LocalTime.of(18, 0),
                LocalTime.of(19, 30), SessionType.REGULAR, status, null, null, false);
    }

    private static <T> T withId(T entity, Long id) {
        ReflectionTestUtils.setField(entity, "id", id);
        return entity;
    }
}
