package com.sudam.domain.makeup.service;

import com.sudam.domain.makeup.dto.request.CreateMakeupRequest.CandidateRequest;
import com.sudam.domain.makeup.dto.response.CreateMakeupResponse;
import com.sudam.domain.makeup.entity.MakeupCandidate;
import com.sudam.domain.makeup.entity.MakeupRequest;
import com.sudam.domain.makeup.enums.MakeupRequestStatus;
import com.sudam.domain.makeup.repository.MakeupRequestRepository;
import com.sudam.domain.participant.entity.Participant;
import com.sudam.domain.participant.enums.ParticipantLabel;
import com.sudam.domain.participant.repository.ParticipantRepository;
import com.sudam.domain.session.dto.response.CancelSessionResponse;
import com.sudam.domain.session.entity.Session;
import com.sudam.domain.session.enums.CancelReason;
import com.sudam.domain.session.enums.SessionStatus;
import com.sudam.domain.session.enums.SessionType;
import com.sudam.domain.session.repository.SessionRepository;
import com.sudam.domain.session.service.LessonCalendar;
import com.sudam.domain.session.service.LessonRef;
import com.sudam.domain.session.service.LessonSlot;
import com.sudam.domain.session.service.SessionCancelService;
import com.sudam.domain.settlement.dto.SettlementResult;
import com.sudam.domain.share.repository.LinkShareRepository;
import com.sudam.domain.share.repository.MakeupShareSentAt;
import com.sudam.domain.tutoring.entity.Tutoring;
import com.sudam.domain.tutoring.repository.TutoringRepository;
import com.sudam.domain.user.entity.TeacherProfile;
import com.sudam.domain.user.entity.User;
import com.sudam.domain.user.enums.Provider;
import com.sudam.domain.user.enums.Subject;
import com.sudam.global.exception.ProjectException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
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
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;

@ExtendWith(MockitoExtension.class)
@DisplayName("MakeupRequestService 보강 요청 생성 · 후보 다시 보내기")
class MakeupRequestServiceTest {

    private static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");
    private static final LocalDate TODAY = LocalDate.of(2026, 10, 7);
    private static final LocalDate LESSON_DATE = LocalDate.of(2026, 10, 14);
    private static final LocalDate CANDIDATE_DATE = LocalDate.of(2026, 10, 20);
    private static final Long TEACHER_ID = 1L;
    private static final Long TUTORING_ID = 10L;
    private static final Long SCHEDULE_ID = 31L;
    private static final Long SESSION_ID = 501L;
    private static final LessonRef PLANNED_REF = LessonRef.ofSchedule(SCHEDULE_ID, LESSON_DATE);
    private static final LessonRef STORED_REF = LessonRef.ofSession(SESSION_ID);
    private static final CandidateRequest CANDIDATE = new CandidateRequest(CANDIDATE_DATE, LocalTime.of(20, 0));

    @Mock private TutoringRepository tutoringRepository;
    @Mock private SessionRepository sessionRepository;
    @Mock private ParticipantRepository participantRepository;
    @Mock private MakeupRequestRepository makeupRequestRepository;
    @Mock private LessonCalendar lessonCalendar;
    @Mock private SessionCancelService sessionCancelService;
    @Mock private LinkShareRepository linkShareRepository;

    private MakeupRequestService makeupRequestService;
    private Tutoring tutoring;

    @BeforeEach
    void setUp() {
        Clock clock = Clock.fixed(TODAY.atStartOfDay(SEOUL).toInstant(), SEOUL);
        makeupRequestService = new MakeupRequestService(tutoringRepository, sessionRepository, participantRepository,
                makeupRequestRepository, lessonCalendar, sessionCancelService, linkShareRepository, clock);

        TeacherProfile teacher = withId(TeacherProfile.create(
                User.createTeacher(Provider.KAKAO, "kakao-1", "teacher@sudam.app"),
                "한서윤", List.of(Subject.ENGLISH), null), TEACHER_ID);
        tutoring = withId(Tutoring.builder().teacher(teacher).subjects(List.of(Subject.ENGLISH))
                .studentName("윤서아").gradeLevel(9).gradeSchoolYear(2026).build(), TUTORING_ID);
    }

    @Test
    @DisplayName("저장 전 회차면 선생님 사정 휴강을 저장하고, 수업 길이로 종료 시각을 계산한 SENT 요청을 만든다")
    void 저장_전_회차() {
        // given
        givenLesson(PLANNED_REF, planned(LESSON_DATE));
        givenReceivableParent(true);
        givenNoOtherLessons();
        given(sessionCancelService.cancel(TEACHER_ID, TUTORING_ID, PLANNED_REF, CancelReason.TEACHER))
                .willReturn(canceled(SESSION_ID));
        givenSave();

        // when
        CreateMakeupResponse response = makeupRequestService.create(TEACHER_ID, TUTORING_ID, PLANNED_REF,
                List.of(CANDIDATE));

        // then
        assertThat(response).isEqualTo(new CreateMakeupResponse(900L, SESSION_ID));
        MakeupRequest saved = captureSaved();
        assertThat(saved.getStatus()).isEqualTo(MakeupRequestStatus.SENT);
        assertThat(saved.getCandidates()).containsExactly(
                new MakeupCandidate(CANDIDATE_DATE, LocalTime.of(20, 0), LocalTime.of(21, 30)));
        assertThat(saved.getCandidatesSentAt()).isEqualTo(TODAY.atStartOfDay());
    }

    @Test
    @DisplayName("이미 휴강한 미인정 회차면 사유와 상관없이 휴강은 그대로 두고 요청만 만든다")
    void 미인정_휴강_회차() {
        // given
        givenLesson(STORED_REF, stored(SessionStatus.CANCELED, false));
        given(makeupRequestRepository.existsByCanceledSessionId(SESSION_ID)).willReturn(false);
        givenReceivableParent(true);
        givenNoOtherLessons();
        givenSave();

        // when
        CreateMakeupResponse response = makeupRequestService.create(TEACHER_ID, TUTORING_ID, STORED_REF,
                List.of(CANDIDATE));

        // then
        assertThat(response.canceledSessionId()).isEqualTo(SESSION_ID);
        then(sessionCancelService).shouldHaveNoInteractions();
    }

    @Test
    @DisplayName("인정 휴강 회차면 MAKEUP409_3")
    void 인정_휴강() {
        // given
        givenLesson(STORED_REF, stored(SessionStatus.CANCELED, true));

        // when & then
        assertError(STORED_REF, List.of(CANDIDATE), "MAKEUP409_3");
    }

    @Test
    @DisplayName("이미 요청이 있는 휴강이면 MAKEUP409_3")
    void 요청_있는_휴강() {
        // given
        givenLesson(STORED_REF, stored(SessionStatus.CANCELED, false));
        given(makeupRequestRepository.existsByCanceledSessionId(SESSION_ID)).willReturn(true);

        // when & then
        assertError(STORED_REF, List.of(CANDIDATE), "MAKEUP409_3");
    }

    @Test
    @DisplayName("기록한 회차면 MAKEUP409_3")
    void 기록한_회차() {
        // given
        givenLesson(STORED_REF, stored(SessionStatus.COMPLETED, true));

        // when & then
        assertError(STORED_REF, List.of(CANDIDATE), "MAKEUP409_3");
    }

    @Test
    @DisplayName("오늘보다 앞선 휴강 전 회차면 MAKEUP409_3")
    void 지난_회차() {
        // given
        LessonRef ref = LessonRef.ofSchedule(SCHEDULE_ID, TODAY.minusDays(7));
        givenLesson(ref, planned(TODAY.minusDays(7)));

        // when & then
        assertError(ref, List.of(CANDIDATE), "MAKEUP409_3");
    }

    @Test
    @DisplayName("과외를 찾지 못하면 MAKEUP404_1")
    void 과외_없음() {
        // given
        given(tutoringRepository.findById(TUTORING_ID)).willReturn(Optional.empty());

        // when & then
        assertError(PLANNED_REF, List.of(CANDIDATE), "MAKEUP404_1");
    }

    @Test
    @DisplayName("회차를 찾지 못하면 MAKEUP404_1")
    void 회차_없음() {
        // given
        given(tutoringRepository.findById(TUTORING_ID)).willReturn(Optional.of(tutoring));
        given(lessonCalendar.findLesson(tutoring, PLANNED_REF)).willReturn(Optional.empty());

        // when & then
        assertError(PLANNED_REF, List.of(CANDIDATE), "MAKEUP404_1");
    }

    @Test
    @DisplayName("카톡을 받을 수 있는 학부모가 없으면 MAKEUP409_2이고 휴강하지 않는다")
    void 수락_학부모_없음() {
        // given
        givenLesson(PLANNED_REF, planned(LESSON_DATE));
        givenReceivableParent(false);

        // when & then
        assertError(PLANNED_REF, List.of(CANDIDATE), "MAKEUP409_2");
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = {"2026-10-07", "2026-10-06"})
    @DisplayName("후보 날짜가 오늘이나 그 이전이면 MAKEUP400_1이고 휴강하지 않는다")
    void 지난_후보_날짜(String date) {
        // given
        givenLesson(PLANNED_REF, planned(LESSON_DATE));
        givenReceivableParent(true);

        // when & then
        assertError(PLANNED_REF, List.of(new CandidateRequest(LocalDate.parse(date), LocalTime.of(20, 0))),
                "MAKEUP400_1");
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = {"08:30", "22:30", "20:15"})
    @DisplayName("후보 시각이 09:00~22:00 · 30분 단위가 아니면 MAKEUP400_2")
    void 고를_수_없는_시각(String time) {
        // given
        givenLesson(PLANNED_REF, planned(LESSON_DATE));
        givenReceivableParent(true);

        // when & then
        assertError(PLANNED_REF, List.of(new CandidateRequest(CANDIDATE_DATE, LocalTime.parse(time))),
                "MAKEUP400_2");
    }

    @Test
    @DisplayName("후보끼리 날짜 · 시각이 같으면 MAKEUP400_3")
    void 중복_후보() {
        // given
        givenLesson(PLANNED_REF, planned(LESSON_DATE));
        givenReceivableParent(true);
        givenNoOtherLessons();

        // when & then
        assertError(PLANNED_REF, List.of(CANDIDATE, CANDIDATE), "MAKEUP400_3");
    }

    @Test
    @DisplayName("다른 수업과 시작 시각이 같으면 MAKEUP409_1이고 휴강하지 않는다")
    void 다른_수업과_같은_시각() {
        // given
        givenLesson(PLANNED_REF, planned(LESSON_DATE));
        givenReceivableParent(true);
        LessonSlot other = new LessonSlot(11L, null, 41L, CANDIDATE_DATE, CANDIDATE_DATE, LocalTime.of(20, 0),
                LocalTime.of(21, 0), SessionType.REGULAR, SessionStatus.SCHEDULED, null, null, false);
        given(lessonCalendar.findTeacherLessonsOn(TEACHER_ID, CANDIDATE_DATE)).willReturn(List.of(other));

        // when & then
        assertError(PLANNED_REF, List.of(CANDIDATE), "MAKEUP409_1");
    }

    @Test
    @DisplayName("같은 시각이어도 휴강 회차와 보강할 회차 자신은 겹침에서 뺀다")
    void 휴강_자기_자신_제외() {
        // given: 10/21 18:00 수업을 휴강하면서 같은 날 같은 시각을 후보로 고른다
        LocalDate date = LocalDate.of(2026, 10, 21);
        LessonRef ref = LessonRef.ofSchedule(SCHEDULE_ID, date);
        LessonSlot self = planned(date);
        givenLesson(ref, self);
        givenReceivableParent(true);
        LessonSlot canceledOther = new LessonSlot(11L, 777L, 41L, date, date, LocalTime.of(18, 0),
                LocalTime.of(19, 0), SessionType.REGULAR, SessionStatus.CANCELED, false, null, false);
        given(lessonCalendar.findTeacherLessonsOn(TEACHER_ID, date)).willReturn(List.of(self, canceledOther));
        given(sessionCancelService.cancel(TEACHER_ID, TUTORING_ID, ref, CancelReason.TEACHER))
                .willReturn(canceled(SESSION_ID));
        givenSave();

        // when
        CreateMakeupResponse response = makeupRequestService.create(TEACHER_ID, TUTORING_ID, ref,
                List.of(new CandidateRequest(date, LocalTime.of(18, 0))));

        // then
        assertThat(response.canceledSessionId()).isEqualTo(SESSION_ID);
    }

    @Test
    @DisplayName("후보 다시 보내기는 휴강한 회차의 수업 길이로 종료 시각을 계산해 후보를 바꾸고 SENT로 돌린다")
    void 다시_보내기() {
        // given
        MakeupRequest request = givenOtherDateRequest();
        given(lessonCalendar.findLesson(tutoring, STORED_REF))
                .willReturn(Optional.of(stored(SessionStatus.CANCELED, false)));
        givenNoOtherLessons();

        // when
        makeupRequestService.resend(TEACHER_ID, TUTORING_ID, 900L, List.of(CANDIDATE));

        // then
        assertThat(request.getStatus()).isEqualTo(MakeupRequestStatus.SENT);
        assertThat(request.getCandidates()).containsExactly(
                new MakeupCandidate(CANDIDATE_DATE, LocalTime.of(20, 0), LocalTime.of(21, 30)));
        assertThat(request.getCandidatesSentAt()).isEqualTo(TODAY.atStartOfDay());
        // 학부모 답변과 겹쳐도 덮어쓰지 않도록 요청 행을 잠근다.
        then(makeupRequestRepository).should().findByIdForUpdate(900L);
    }

    @Test
    @DisplayName("경로의 과외와 요청의 과외가 다르면 MAKEUP404_2")
    void 다시_보내기_다른_과외() {
        // given
        givenOtherDateRequest();

        // when & then
        assertThatThrownBy(() -> makeupRequestService.resend(TEACHER_ID, 99L, 900L, List.of(CANDIDATE)))
                .isInstanceOf(ProjectException.class)
                .extracting(e -> ((ProjectException) e).getErrorCode().getCode())
                .isEqualTo("MAKEUP404_2");
    }

    @Test
    @DisplayName("다시 보낼 후보가 검사에 걸리면 그 에러이고 후보를 바꾸지 않는다")
    void 다시_보내기_후보_검사() {
        // given
        MakeupRequest request = givenOtherDateRequest();
        given(lessonCalendar.findLesson(tutoring, STORED_REF))
                .willReturn(Optional.of(stored(SessionStatus.CANCELED, false)));
        CandidateRequest past = new CandidateRequest(TODAY, LocalTime.of(20, 0));

        // when & then
        assertThatThrownBy(() -> makeupRequestService.resend(TEACHER_ID, TUTORING_ID, 900L, List.of(past)))
                .isInstanceOf(ProjectException.class)
                .extracting(e -> ((ProjectException) e).getErrorCode().getCode())
                .isEqualTo("MAKEUP400_1");
        assertThat(request.getStatus()).isEqualTo(MakeupRequestStatus.OTHER_DATE_REQUESTED);
    }

    @Test
    @DisplayName("남은 후보가 있어도 마지막 보강 카톡이 48시간 지났으면 후보를 다시 보낸다")
    void 다시_보내기_48시간_무응답() {
        // given: 10/9 후보를 3일 전에 보내고 카톡도 3일 전에 보냄
        MakeupRequest request = givenWaitingRequest();
        givenLastSharedAt(TODAY.minusDays(3).atTime(1, 0));
        given(lessonCalendar.findLesson(tutoring, STORED_REF))
                .willReturn(Optional.of(stored(SessionStatus.CANCELED, false)));
        givenNoOtherLessons();

        // when
        makeupRequestService.resend(TEACHER_ID, TUTORING_ID, 900L, List.of(CANDIDATE));

        // then
        assertThat(request.getCandidates()).extracting(MakeupCandidate::date).containsExactly(CANDIDATE_DATE);
        assertThat(request.getCandidatesSentAt()).isEqualTo(TODAY.atStartOfDay());
    }

    @Test
    @DisplayName("남은 후보가 있고 마지막 보강 카톡이 48시간 전이 아니면 MAKEUP409_5이고 후보를 바꾸지 않는다")
    void 다시_보내기_답_기다리는_중() {
        // given
        MakeupRequest request = givenWaitingRequest();
        givenLastSharedAt(TODAY.minusDays(1).atStartOfDay());
        given(lessonCalendar.findLesson(tutoring, STORED_REF))
                .willReturn(Optional.of(stored(SessionStatus.CANCELED, false)));
        givenNoOtherLessons();

        // when & then
        assertThatThrownBy(() -> makeupRequestService.resend(TEACHER_ID, TUTORING_ID, 900L, List.of(CANDIDATE)))
                .isInstanceOf(ProjectException.class)
                .extracting(e -> ((ProjectException) e).getErrorCode().getCode())
                .isEqualTo("MAKEUP409_5");
        assertThat(request.getCandidatesSentAt()).isEqualTo(TODAY.minusDays(3).atStartOfDay());
    }

    // 휴강 회차(SESSION_ID)의 보강 요청(900)에 학부모가 다른 날짜를 요청한 상태
    private MakeupRequest givenOtherDateRequest() {
        MakeupRequest request = givenWaitingRequest();
        request.requestOtherDate(TODAY.minusDays(1).atStartOfDay());
        return request;
    }

    // 휴강 회차(SESSION_ID)의 보강 요청(900). 10/9 20:00 후보를 3일 전에 보내고 학부모 답을 기다린다(SENT).
    private MakeupRequest givenWaitingRequest() {
        Session canceled = withId(Session.cancelRegular(tutoring, null, null, LESSON_DATE, CancelReason.TEACHER,
                false, TODAY.minusDays(4).atStartOfDay()), SESSION_ID);
        MakeupRequest request = withId(MakeupRequest.send(canceled, List.of(new MakeupCandidate(
                LocalDate.of(2026, 10, 9), LocalTime.of(20, 0), LocalTime.of(21, 30))),
                TODAY.minusDays(3).atStartOfDay()), 900L);
        given(makeupRequestRepository.findWithTutoringById(900L)).willReturn(Optional.of(request));
        return request;
    }

    private void givenLastSharedAt(LocalDateTime sentAt) {
        given(linkShareRepository.findLastMakeupSentAt(List.of(900L)))
                .willReturn(List.of(new MakeupShareSentAt(900L, sentAt)));
    }

    private void assertError(LessonRef ref, List<CandidateRequest> candidates, String code) {
        assertThatThrownBy(() -> makeupRequestService.create(TEACHER_ID, TUTORING_ID, ref, candidates))
                .isInstanceOf(ProjectException.class)
                .extracting(e -> ((ProjectException) e).getErrorCode().getCode())
                .isEqualTo(code);
        // 검사가 실패하면 휴강도 요청도 저장하지 않는다.
        then(sessionCancelService).shouldHaveNoInteractions();
        then(makeupRequestRepository).should(never()).save(any());
    }

    private void givenLesson(LessonRef ref, LessonSlot lesson) {
        given(tutoringRepository.findById(TUTORING_ID)).willReturn(Optional.of(tutoring));
        given(lessonCalendar.findLesson(tutoring, ref)).willReturn(Optional.of(lesson));
    }

    // 카톡을 받을 수 있는 학부모: 초대 수락 전(PENDING)이고 링크가 있는 어머님. 없으면 빈 목록.
    private void givenReceivableParent(boolean exists) {
        Participant mother = Participant.createParent(tutoring, ParticipantLabel.MOTHER, "01024680525");
        mother.issueLinkToken("tokenA", TODAY.atStartOfDay());
        given(participantRepository.findShareableParents(List.of(TUTORING_ID)))
                .willReturn(exists ? List.of(mother) : List.of());
    }

    private void givenNoOtherLessons() {
        given(lessonCalendar.findTeacherLessonsOn(TEACHER_ID, CANDIDATE_DATE)).willReturn(List.of());
    }

    private void givenSave() {
        given(sessionRepository.getReferenceById(SESSION_ID)).willReturn(mock(Session.class));
        given(makeupRequestRepository.save(any(MakeupRequest.class)))
                .willAnswer(invocation -> withId(invocation.getArgument(0), 900L));
    }

    private MakeupRequest captureSaved() {
        ArgumentCaptor<MakeupRequest> captor = ArgumentCaptor.forClass(MakeupRequest.class);
        then(makeupRequestRepository).should().save(captor.capture());
        return captor.getValue();
    }

    private static CancelSessionResponse canceled(Long sessionId) {
        return new CancelSessionResponse(sessionId, CancelReason.TEACHER, false, 3, 8, true,
                SettlementResult.notSettled());
    }

    // 계산된 예정 회차 (18:00~19:30, 90분)
    private static LessonSlot planned(LocalDate date) {
        return new LessonSlot(TUTORING_ID, null, SCHEDULE_ID, date, date, LocalTime.of(18, 0),
                LocalTime.of(19, 30), SessionType.REGULAR, SessionStatus.SCHEDULED, null, null, false);
    }

    private static LessonSlot stored(SessionStatus status, boolean recognized) {
        return new LessonSlot(TUTORING_ID, SESSION_ID, SCHEDULE_ID, LESSON_DATE, LESSON_DATE, LocalTime.of(18, 0),
                LocalTime.of(19, 30), SessionType.REGULAR, status, recognized, null, false);
    }

    private static <T> T withId(T entity, Long id) {
        ReflectionTestUtils.setField(entity, "id", id);
        return entity;
    }
}
