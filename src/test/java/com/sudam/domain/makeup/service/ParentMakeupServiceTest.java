package com.sudam.domain.makeup.service;

import com.sudam.domain.makeup.dto.request.AnswerMakeupRequest;
import com.sudam.domain.makeup.dto.response.ParentMakeupResponse;
import com.sudam.domain.makeup.entity.MakeupCandidate;
import com.sudam.domain.makeup.entity.MakeupRequest;
import com.sudam.domain.makeup.enums.MakeupChoice;
import com.sudam.domain.makeup.enums.MakeupRequestStatus;
import com.sudam.domain.makeup.repository.MakeupRequestRepository;
import com.sudam.domain.participant.entity.Participant;
import com.sudam.domain.participant.enums.ParticipantLabel;
import com.sudam.domain.participant.service.ParticipantLinkService;
import com.sudam.domain.push.service.PushNotificationService;
import com.sudam.domain.session.entity.Session;
import com.sudam.domain.session.enums.CancelReason;
import com.sudam.domain.session.enums.SessionStatus;
import com.sudam.domain.session.enums.SessionType;
import com.sudam.domain.session.repository.SessionRepository;
import com.sudam.domain.tutoring.entity.Tutoring;
import com.sudam.domain.user.entity.TeacherProfile;
import com.sudam.domain.user.entity.User;
import com.sudam.domain.user.enums.Provider;
import com.sudam.domain.user.enums.Subject;
import com.sudam.global.exception.ProjectException;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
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
import static org.mockito.Mockito.never;

@ExtendWith(MockitoExtension.class)
@DisplayName("ParentMakeupService 학부모 보강 링크 조회 · 답변")
class ParentMakeupServiceTest {

    private static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");
    private static final LocalDateTime NOW = LocalDateTime.of(2026, 10, 1, 21, 0);
    private static final String TOKEN = "mother-token";
    private static final Long MAKEUP_REQUEST_ID = 41L;
    private static final Long PARENT_ID = 31L;

    @Mock private ParticipantLinkService participantLinkService;
    @Mock private MakeupRequestRepository makeupRequestRepository;
    @Mock private SessionRepository sessionRepository;
    @Mock private PushNotificationService pushNotificationService;

    private ParentMakeupService parentMakeupService;
    private Tutoring tutoring;
    private Participant parent;
    private MakeupRequest makeupRequest;

    @BeforeEach
    void setUp() {
        parentMakeupService = new ParentMakeupService(participantLinkService, makeupRequestRepository,
                sessionRepository, pushNotificationService, Clock.fixed(NOW.atZone(SEOUL).toInstant(), SEOUL));

        TeacherProfile teacher = withId(TeacherProfile.create(
                User.createTeacher(Provider.KAKAO, "kakao-1", "teacher@sudam.app"), "한서윤", List.of(Subject.ENGLISH), null),
                1L);
        tutoring = withId(Tutoring.builder().teacher(teacher).subjects(List.of(Subject.ENGLISH))
                .studentName("윤서아").gradeLevel(9).gradeSchoolYear(2026).build(), 10L);
        parent = withId(Participant.createParent(tutoring, ParticipantLabel.MOTHER, "01000000002"), PARENT_ID);

        // 2026-10-08(목) 휴강, 후보 [0] 10-10 18:00 (아직 안 지남) · [1] 10-01 20:00 (NOW보다 이르므로 만료)
        Session canceled = withId(Session.cancelRegular(tutoring, null, null, LocalDate.of(2026, 10, 8),
                CancelReason.TEACHER, false, NOW.minusDays(1)), 301L);
        makeupRequest = withId(MakeupRequest.send(canceled, List.of(
                new MakeupCandidate(LocalDate.of(2026, 10, 10), LocalTime.of(18, 0), LocalTime.of(19, 30)),
                new MakeupCandidate(LocalDate.of(2026, 10, 1), LocalTime.of(20, 0), LocalTime.of(21, 30))),
                NOW.minusDays(1)), MAKEUP_REQUEST_ID);
    }

    @Test
    @DisplayName("링크를 열면 휴강 날짜 · 상태 · 순번과 만료 여부를 붙인 후보를 돌려주고 초대 수락을 처리한다")
    void 보강_링크_열기() {
        // given
        givenOwnRequest();

        // when
        ParentMakeupResponse response = parentMakeupService.get(TOKEN, MAKEUP_REQUEST_ID);

        // then
        assertThat(response.canceledDate()).isEqualTo(LocalDate.of(2026, 10, 8));
        assertThat(response.status()).isEqualTo(MakeupRequestStatus.SENT);
        assertThat(response.candidates()).containsExactly(
                new ParentMakeupResponse.Candidate(0, LocalDate.of(2026, 10, 10), LocalTime.of(18, 0), false),
                new ParentMakeupResponse.Candidate(1, LocalDate.of(2026, 10, 1), LocalTime.of(20, 0), true));
        assertThat(response.selectedDate()).isNull();
        assertThat(response.selectedStartTime()).isNull();
        then(participantLinkService).should().acceptInvite(parent);
    }

    @Test
    @DisplayName("다른 과외의 보강 요청이면 MAKEUP404_2")
    void 다른_과외의_요청() {
        // given
        Tutoring other = withId(Tutoring.builder().teacher(tutoring.getTeacher()).subjects(List.of(Subject.MATH))
                .studentName("김민준").gradeLevel(7).gradeSchoolYear(2026).build(), 11L);
        given(participantLinkService.resolveParent(TOKEN))
                .willReturn(withId(Participant.createParent(other, ParticipantLabel.FATHER, "01000000003"), 32L));
        given(makeupRequestRepository.findWithTutoringById(MAKEUP_REQUEST_ID)).willReturn(Optional.of(makeupRequest));

        // when & then
        assertErrorCode(() -> parentMakeupService.get(TOKEN, MAKEUP_REQUEST_ID), "MAKEUP404_2");
    }

    @Test
    @DisplayName("후보를 고르면 그 날짜 · 시각의 보강 예정 회차를 만들고 SELECTED로 확정한 뒤 선생님께 푸시를 보낸다")
    void 후보_확정() {
        // given
        givenOwnRequest();
        given(sessionRepository.save(any(Session.class))).willAnswer(invocation -> withId(invocation.getArgument(0), 501L));

        // when
        ParentMakeupResponse response = parentMakeupService.answer(TOKEN, MAKEUP_REQUEST_ID,
                new AnswerMakeupRequest(MakeupChoice.CANDIDATE, 0));

        // then
        ArgumentCaptor<Session> captor = ArgumentCaptor.forClass(Session.class);
        then(sessionRepository).should().save(captor.capture());
        Session makeupSession = captor.getValue();
        assertThat(makeupSession.getSessionType()).isEqualTo(SessionType.MAKEUP);
        assertThat(makeupSession.getStatus()).isEqualTo(SessionStatus.SCHEDULED);
        assertThat(makeupSession.getSessionDate()).isEqualTo(LocalDate.of(2026, 10, 10));
        assertThat(makeupSession.getStartTime()).isEqualTo(LocalTime.of(18, 0));
        assertThat(makeupSession.getEndTime()).isEqualTo(LocalTime.of(19, 30));
        assertThat(makeupSession.getSchedule()).isNull();
        assertThat(makeupSession.getTutoring()).isSameAs(tutoring);

        assertThat(makeupRequest.getStatus()).isEqualTo(MakeupRequestStatus.SELECTED);
        assertThat(makeupRequest.getSelectedBy()).isSameAs(parent);
        assertThat(makeupRequest.getSelectedAt()).isEqualTo(NOW);
        assertThat(makeupRequest.getMakeupSession()).isSameAs(makeupSession);
        // 선생님 다시 보내기 · 다른 학부모 답변과 겹쳐도 덮어쓰지 않도록 요청 행을 잠근다.
        then(makeupRequestRepository).should().findByIdForUpdate(MAKEUP_REQUEST_ID);
        assertThat(response.status()).isEqualTo(MakeupRequestStatus.SELECTED);
        assertThat(response.selectedDate()).isEqualTo(LocalDate.of(2026, 10, 10));
        assertThat(response.selectedStartTime()).isEqualTo(LocalTime.of(18, 0));
        then(pushNotificationService).should()
                .makeupSelected(1L, "윤서아", LocalDate.of(2026, 10, 10), LocalTime.of(18, 0));
    }

    @ParameterizedTest(name = "후보 순번 {0}")
    @ValueSource(ints = {1, 2})
    @DisplayName("지난 후보(1)나 없는 후보(2)를 고르면 MAKEUP400_4이고 보강 회차를 만들지 않는다")
    void 고를_수_없는_후보(int candidateIndex) {
        // given
        givenOwnRequest();

        // when & then
        assertErrorCode(() -> parentMakeupService.answer(TOKEN, MAKEUP_REQUEST_ID,
                new AnswerMakeupRequest(MakeupChoice.CANDIDATE, candidateIndex)), "MAKEUP400_4");
        then(sessionRepository).should(never()).save(any());
    }

    @ParameterizedTest(name = "{0}")
    @EnumSource(value = MakeupRequestStatus.class, names = {"SELECTED", "OTHER_DATE_REQUESTED"})
    @DisplayName("이미 확정했거나 다른 날짜를 요청한 요청에 후보를 고르면 MAKEUP409_4이고 푸시를 보내지 않는다")
    void 이미_답한_요청에_후보_확정(MakeupRequestStatus status) {
        // given
        ReflectionTestUtils.setField(makeupRequest, "status", status);
        givenOwnRequest();
        given(sessionRepository.save(any(Session.class))).willAnswer(invocation -> invocation.getArgument(0));

        // when & then
        assertErrorCode(() -> parentMakeupService.answer(TOKEN, MAKEUP_REQUEST_ID,
                new AnswerMakeupRequest(MakeupChoice.CANDIDATE, 0)), "MAKEUP409_4");
        assertThat(makeupRequest.getStatus()).isEqualTo(status);
        then(pushNotificationService).should(never()).makeupSelected(any(), any(), any(), any());
    }

    @Test
    @DisplayName("다른 날짜를 요청하면 지난 후보가 있어도 OTHER_DATE_REQUESTED가 되고 요청 시각을 남긴 뒤 선생님께 푸시를 보낸다")
    void 다른_날짜_요청() {
        // given
        givenOwnRequest();

        // when
        ParentMakeupResponse response = parentMakeupService.answer(TOKEN, MAKEUP_REQUEST_ID,
                new AnswerMakeupRequest(MakeupChoice.OTHER_DATE, null));

        // then
        assertThat(makeupRequest.getStatus()).isEqualTo(MakeupRequestStatus.OTHER_DATE_REQUESTED);
        assertThat(makeupRequest.getOtherDateRequestedAt()).isEqualTo(NOW);
        assertThat(response.status()).isEqualTo(MakeupRequestStatus.OTHER_DATE_REQUESTED);
        assertThat(response.selectedDate()).isNull();
        assertThat(response.selectedStartTime()).isNull();
        then(sessionRepository).should(never()).save(any());
        then(pushNotificationService).should().makeupOtherDateRequested(1L, 10L, "윤서아");
    }

    @Test
    @DisplayName("이미 다른 날짜를 요청했으면 다시 요청해도 성공하고 처음 요청 시각을 그대로 두며 푸시를 다시 보내지 않는다")
    void 다른_날짜_재요청() {
        // given
        LocalDateTime firstRequestedAt = NOW.minusHours(2);
        makeupRequest.requestOtherDate(firstRequestedAt);
        givenOwnRequest();

        // when
        parentMakeupService.answer(TOKEN, MAKEUP_REQUEST_ID, new AnswerMakeupRequest(MakeupChoice.OTHER_DATE, null));

        // then
        assertThat(makeupRequest.getStatus()).isEqualTo(MakeupRequestStatus.OTHER_DATE_REQUESTED);
        assertThat(makeupRequest.getOtherDateRequestedAt()).isEqualTo(firstRequestedAt);
        then(pushNotificationService).should(never()).makeupOtherDateRequested(any(), any(), any());
    }

    @Test
    @DisplayName("이미 확정한 요청에 다른 날짜를 요청하면 MAKEUP409_4")
    void 확정_뒤_다른_날짜_요청() {
        // given
        ReflectionTestUtils.setField(makeupRequest, "status", MakeupRequestStatus.SELECTED);
        givenOwnRequest();

        // when & then
        assertErrorCode(() -> parentMakeupService.answer(TOKEN, MAKEUP_REQUEST_ID,
                new AnswerMakeupRequest(MakeupChoice.OTHER_DATE, null)), "MAKEUP409_4");
    }

    @Test
    @DisplayName("확정된 링크를 다시 열면 보강 회차의 날짜 · 시작 시각을 돌려준다")
    void 확정된_링크_다시_열기() {
        // given
        selectFirstCandidate();
        givenOwnRequest();

        // when
        ParentMakeupResponse response = parentMakeupService.get(TOKEN, MAKEUP_REQUEST_ID);

        // then
        assertThat(response.status()).isEqualTo(MakeupRequestStatus.SELECTED);
        assertThat(response.selectedDate()).isEqualTo(LocalDate.of(2026, 10, 10));
        assertThat(response.selectedStartTime()).isEqualTo(LocalTime.of(18, 0));
    }

    @Test
    @DisplayName("확정한 뒤 선생님이 보강 시간을 바꿨으면 고른 후보가 아니라 바뀐 시각을 돌려준다")
    void 확정_뒤_시간_변경() {
        // given
        Session makeupSession = selectFirstCandidate();
        makeupSession.changeTime(LocalTime.of(19, 30), LocalTime.of(21, 0), NOW);
        givenOwnRequest();

        // when
        ParentMakeupResponse response = parentMakeupService.get(TOKEN, MAKEUP_REQUEST_ID);

        // then
        assertThat(response.selectedDate()).isEqualTo(LocalDate.of(2026, 10, 10));
        assertThat(response.selectedStartTime()).isEqualTo(LocalTime.of(19, 30));
        assertThat(response.candidates().getFirst().startTime()).isEqualTo(LocalTime.of(18, 0));
    }

    @Test
    @DisplayName("확정한 보강이 다시 휴강되면 취소된 날짜를 확정 일정으로 보여 주지 않도록 null이다")
    void 확정한_보강이_휴강됨() {
        // given
        Session makeupSession = selectFirstCandidate();
        makeupSession.cancel(null, CancelReason.TEACHER, false, NOW);
        givenOwnRequest();

        // when
        ParentMakeupResponse response = parentMakeupService.get(TOKEN, MAKEUP_REQUEST_ID);

        // then
        assertThat(response.status()).isEqualTo(MakeupRequestStatus.SELECTED);
        assertThat(response.selectedDate()).isNull();
        assertThat(response.selectedStartTime()).isNull();
    }

    // 후보 [0] 10-10 18:00으로 이미 확정한 상태
    private Session selectFirstCandidate() {
        Session makeupSession = withId(Session.scheduleMakeup(tutoring, LocalDate.of(2026, 10, 10),
                LocalTime.of(18, 0), LocalTime.of(19, 30)), 501L);
        makeupRequest.select(parent, makeupSession, NOW.minusHours(1));
        return makeupSession;
    }

    private void givenOwnRequest() {
        given(participantLinkService.resolveParent(TOKEN)).willReturn(parent);
        given(makeupRequestRepository.findWithTutoringById(MAKEUP_REQUEST_ID)).willReturn(Optional.of(makeupRequest));
    }

    private static <T> T withId(T entity, Long id) {
        ReflectionTestUtils.setField(entity, "id", id);
        return entity;
    }

    private static void assertErrorCode(ThrowingCallable call, String code) {
        assertThatThrownBy(call)
                .isInstanceOf(ProjectException.class)
                .extracting(e -> ((ProjectException) e).getErrorCode().getCode())
                .isEqualTo(code);
    }
}
