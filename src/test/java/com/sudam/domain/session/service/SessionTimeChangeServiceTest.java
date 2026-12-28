package com.sudam.domain.session.service;

import com.sudam.domain.participant.enums.NotificationConsent;
import com.sudam.domain.participant.enums.ParticipantRole;
import com.sudam.domain.participant.repository.ParticipantRepository;
import com.sudam.domain.payment.PaymentFixtures;
import com.sudam.domain.session.dto.response.TimeChangeOptionsResponse;
import com.sudam.domain.session.dto.response.TimeChangeResponse;
import com.sudam.domain.session.entity.Session;
import com.sudam.domain.session.entity.SessionTimeChange;
import com.sudam.domain.session.enums.SessionStatus;
import com.sudam.domain.session.enums.SessionType;
import com.sudam.domain.session.enums.TimeChangeStatus;
import com.sudam.domain.session.exception.SessionException;
import com.sudam.domain.session.exception.code.SessionErrorCode;
import com.sudam.domain.session.repository.SessionRepository;
import com.sudam.domain.session.repository.SessionTimeChangeRepository;
import com.sudam.domain.share.enums.ShareKind;
import com.sudam.domain.share.enums.ShareSourceType;
import com.sudam.domain.share.service.LinkShareRecorder;
import com.sudam.domain.tutoring.entity.Tutoring;
import com.sudam.domain.tutoring.entity.TutoringSchedule;
import com.sudam.domain.tutoring.repository.TutoringRepository;
import com.sudam.domain.tutoring.repository.TutoringScheduleRepository;
import com.sudam.domain.user.entity.TeacherProfile;
import com.sudam.domain.user.enums.Subject;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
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
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;

@ExtendWith(MockitoExtension.class)
@DisplayName("SessionTimeChangeService 수업 시간 바꾸기")
class SessionTimeChangeServiceTest {

    private static final Long TEACHER_ID = 1L;
    private static final Long TUTORING_ID = 31L;
    private static final Long SCHEDULE_ID = 7L;
    private static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");
    // 2026-12-14 (월) 15:00. 바꿀 회차는 12-16 (수) 18:00~19:30.
    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 14, 15, 0);
    private static final LocalDate LESSON_DATE = LocalDate.of(2026, 12, 16);
    private static final LessonRef REF = LessonRef.ofSchedule(SCHEDULE_ID, LESSON_DATE);

    @Mock private TutoringRepository tutoringRepository;
    @Mock private TutoringScheduleRepository tutoringScheduleRepository;
    @Mock private SessionRepository sessionRepository;
    @Mock private SessionTimeChangeRepository timeChangeRepository;
    @Mock private ParticipantRepository participantRepository;
    @Mock private LessonCalendar lessonCalendar;
    @Mock private LinkShareRecorder linkShareRecorder;

    private SessionTimeChangeService service;
    private TeacherProfile teacher;
    private Tutoring tutoring;
    private TutoringSchedule schedule;

    @BeforeEach
    void setUp() {
        Clock clock = Clock.fixed(NOW.atZone(SEOUL).toInstant(), SEOUL);
        service = new SessionTimeChangeService(tutoringRepository, tutoringScheduleRepository, sessionRepository,
                timeChangeRepository, participantRepository, lessonCalendar, linkShareRecorder, clock);
        teacher = PaymentFixtures.teacher(TEACHER_ID, "한서윤");
        tutoring = Tutoring.builder().teacher(teacher).subjects(List.of(Subject.ENGLISH)).studentName("윤서아")
                .gradeLevel(8).gradeSchoolYear(2026).build();
        ReflectionTestUtils.setField(tutoring, "id", TUTORING_ID);
        schedule = mock(TutoringSchedule.class);
    }

    private static LessonSlot planned(LocalDate date, int hour, int minute, int endHour, int endMinute) {
        return new LessonSlot(TUTORING_ID, null, SCHEDULE_ID, date, date, LocalTime.of(hour, minute),
                LocalTime.of(endHour, endMinute), SessionType.REGULAR, SessionStatus.SCHEDULED, null, null, false);
    }

    private static LessonSlot other(long sessionId, int hour, int endHour, SessionStatus status) {
        return new LessonSlot(40L, sessionId, null, null, LESSON_DATE, LocalTime.of(hour, 0), LocalTime.of(endHour, 0),
                SessionType.MAKEUP, status, null, null, false);
    }

    private void givenParent(boolean accepted) {
        given(participantRepository.existsByTutoringIdAndRoleAndNotificationConsentAndRemovedAtIsNull(TUTORING_ID,
                ParticipantRole.PARENT, NotificationConsent.AGREED)).willReturn(accepted);
    }

    @Nested
    @DisplayName("시간 칩")
    class Options {

        @Test
        @DisplayName("09:00~22:00 30분 단위에서 지금 시각과 다른 수업(휴강 제외)과 겹치는 시각을 뺀다")
        void 칩() {
            // given
            LessonSlot lesson = planned(LESSON_DATE, 18, 0, 19, 30);
            given(tutoringRepository.findById(TUTORING_ID)).willReturn(Optional.of(tutoring));
            given(lessonCalendar.findLesson(tutoring, REF)).willReturn(Optional.of(lesson));
            // 다른 수업 20:00~21:00, 휴강한 수업 16:00~17:00 (휴강은 막지 않는다), 자기 자신
            given(lessonCalendar.findTeacherLessonsOn(TEACHER_ID, LESSON_DATE)).willReturn(List.of(
                    lesson, other(300L, 20, 21, SessionStatus.SCHEDULED), other(301L, 16, 17, SessionStatus.CANCELED)));
            givenParent(true);

            // when
            TimeChangeOptionsResponse response = service.options(TEACHER_ID, TUTORING_ID, REF);

            // then
            assertThat(response.startTime()).isEqualTo(LocalTime.of(18, 0));
            // 18:30~20:00은 20:00 수업과 맞닿기만 해서 고를 수 있다.
            assertThat(response.options()).contains("09:00", "16:00", "17:30", "18:30", "21:00", "22:00")
                    .doesNotContain("18:00", "19:00", "19:30", "20:00", "20:30", "08:30", "22:30");
            assertThat(response.hasAcceptedParent()).isTrue();
        }

        @Test
        @DisplayName("오늘 회차면 지난 시각은 빠진다")
        void 오늘() {
            // given
            LessonSlot lesson = planned(NOW.toLocalDate(), 18, 0, 19, 0);
            LessonRef todayRef = LessonRef.ofSchedule(SCHEDULE_ID, NOW.toLocalDate());
            given(tutoringRepository.findById(TUTORING_ID)).willReturn(Optional.of(tutoring));
            given(lessonCalendar.findLesson(tutoring, todayRef)).willReturn(Optional.of(lesson));
            given(lessonCalendar.findTeacherLessonsOn(TEACHER_ID, NOW.toLocalDate())).willReturn(List.of(lesson));
            givenParent(false);

            // when
            TimeChangeOptionsResponse response = service.options(TEACHER_ID, TUTORING_ID, todayRef);

            // then
            assertThat(response.options()).first().isEqualTo("15:30");
            assertThat(response.hasAcceptedParent()).isFalse();
        }
    }

    @Nested
    @DisplayName("요청")
    class Request {

        @BeforeEach
        void lock() {
            given(tutoringRepository.findByIdForUpdate(TUTORING_ID)).willReturn(Optional.of(tutoring));
        }

        @Test
        @DisplayName("요청하면 길이를 지킨 REQUESTED만 남고, 같은 회차의 이전 요청은 대체된다")
        void 요청() {
            // given
            LessonSlot lesson = planned(LESSON_DATE, 18, 0, 19, 30);
            given(lessonCalendar.findLesson(tutoring, REF)).willReturn(Optional.of(lesson));
            given(lessonCalendar.findTeacherLessonsOn(TEACHER_ID, LESSON_DATE)).willReturn(List.of(lesson));
            given(schedule.getId()).willReturn(SCHEDULE_ID);
            SessionTimeChange previous = SessionTimeChange.request(tutoring, lesson, schedule, null,
                    LocalTime.of(20, 0), LocalTime.of(21, 30));
            given(timeChangeRepository.findByStatusIn(List.of(TUTORING_ID), TimeChangeStatus.REQUESTED, LESSON_DATE,
                    LESSON_DATE)).willReturn(List.of(previous));
            given(tutoringScheduleRepository.getReferenceById(SCHEDULE_ID)).willReturn(schedule);
            given(timeChangeRepository.save(any(SessionTimeChange.class))).willAnswer(invocation -> {
                SessionTimeChange change = invocation.getArgument(0);
                ReflectionTestUtils.setField(change, "id", 90L);
                return change;
            });

            // when
            TimeChangeResponse response = service.request(TEACHER_ID, TUTORING_ID, REF, LocalTime.of(19, 0));

            // then
            assertThat(response.timeChangeId()).isEqualTo(90L);
            assertThat(response.status()).isEqualTo(TimeChangeStatus.REQUESTED);
            assertThat(response.beforeStartTime()).isEqualTo(LocalTime.of(18, 0));
            assertThat(response.afterStartTime()).isEqualTo(LocalTime.of(19, 0));
            assertThat(response.afterEndTime()).isEqualTo(LocalTime.of(20, 30));
            assertThat(previous.getStatus()).isEqualTo(TimeChangeStatus.CANCELED);
            then(sessionRepository).should(never()).save(any());
        }

        @Test
        @DisplayName("30분 단위가 아니거나 09~22시 밖이거나 지금 시각과 같으면 SESSION400_1")
        void 시각_형식() {
            // given
            LessonSlot lesson = planned(LESSON_DATE, 18, 0, 19, 30);
            given(lessonCalendar.findLesson(tutoring, REF)).willReturn(Optional.of(lesson));

            // when & then
            for (LocalTime time : List.of(LocalTime.of(19, 15), LocalTime.of(8, 30), LocalTime.of(22, 30),
                    LocalTime.of(18, 0))) {
                assertThatThrownBy(() -> service.request(TEACHER_ID, TUTORING_ID, REF, time))
                        .isInstanceOf(SessionException.class)
                        .extracting("errorCode").isEqualTo(SessionErrorCode.INVALID_CHANGE_TIME);
            }
        }

        @Test
        @DisplayName("같은 날 다른 수업과 시간이 겹치면 SESSION409_5 (끝과 시작이 맞닿는 것은 괜찮다)")
        void 겹침() {
            // given
            LessonSlot lesson = planned(LESSON_DATE, 18, 0, 19, 30);
            given(lessonCalendar.findLesson(tutoring, REF)).willReturn(Optional.of(lesson));
            given(lessonCalendar.findTeacherLessonsOn(TEACHER_ID, LESSON_DATE))
                    .willReturn(List.of(lesson, other(300L, 20, 21, SessionStatus.SCHEDULED)));

            // when & then: 19:00~20:30은 20:00~21:00과 겹친다.
            assertThatThrownBy(() -> service.request(TEACHER_ID, TUTORING_ID, REF, LocalTime.of(19, 0)))
                    .extracting("errorCode").isEqualTo(SessionErrorCode.CHANGE_TIME_TAKEN);
        }

        @Test
        @DisplayName("초대를 수락한 학부모가 없어도 요청할 수 있다 (수락 여부를 묻지 않는다)")
        void 수락_전_요청() {
            // given
            LessonSlot lesson = planned(LESSON_DATE, 18, 0, 19, 30);
            given(lessonCalendar.findLesson(tutoring, REF)).willReturn(Optional.of(lesson));
            given(lessonCalendar.findTeacherLessonsOn(TEACHER_ID, LESSON_DATE)).willReturn(List.of(lesson));
            given(tutoringScheduleRepository.getReferenceById(SCHEDULE_ID)).willReturn(schedule);
            given(timeChangeRepository.save(any(SessionTimeChange.class)))
                    .willAnswer(invocation -> invocation.getArgument(0));

            // when
            TimeChangeResponse response = service.request(TEACHER_ID, TUTORING_ID, REF, LocalTime.of(19, 0));

            // then
            assertThat(response.status()).isEqualTo(TimeChangeStatus.REQUESTED);
            then(participantRepository).shouldHaveNoInteractions();
        }

        @Test
        @DisplayName("지난 회차 · 이미 시작한 오늘 회차 · 기록한 회차는 SESSION409_4")
        void 바꿀_수_없는_회차() {
            // given
            LessonSlot past = planned(NOW.toLocalDate().minusDays(1), 18, 0, 19, 30);
            LessonSlot started = planned(NOW.toLocalDate(), 14, 0, 15, 30);
            LessonSlot recorded = new LessonSlot(TUTORING_ID, 500L, SCHEDULE_ID, LESSON_DATE, LESSON_DATE,
                    LocalTime.of(18, 0), LocalTime.of(19, 30), SessionType.REGULAR, SessionStatus.COMPLETED, true,
                    3L, false);

            // when & then
            for (LessonSlot lesson : List.of(past, started, recorded)) {
                given(lessonCalendar.findLesson(tutoring, REF)).willReturn(Optional.of(lesson));
                assertThatThrownBy(() -> service.request(TEACHER_ID, TUTORING_ID, REF, LocalTime.of(20, 0)))
                        .extracting("errorCode").isEqualTo(SessionErrorCode.NOT_CHANGEABLE_LESSON);
            }
        }

        @Test
        @DisplayName("다른 선생님의 과외면 SESSION404_1")
        void 남의_과외() {
            // given
            ReflectionTestUtils.setField(tutoring, "teacher", PaymentFixtures.teacher(2L, "김하늘"));

            // when & then
            assertThatThrownBy(() -> service.request(TEACHER_ID, TUTORING_ID, REF, LocalTime.of(19, 0)))
                    .extracting("errorCode").isEqualTo(SessionErrorCode.SESSION_NOT_FOUND);
        }
    }

    @Nested
    @DisplayName("반영")
    class Apply {

        private SessionTimeChange change;

        @BeforeEach
        void setUp() {
            change = SessionTimeChange.request(tutoring, planned(LESSON_DATE, 18, 0, 19, 30), schedule, null,
                    LocalTime.of(19, 0), LocalTime.of(20, 30));
            ReflectionTestUtils.setField(change, "id", 90L);
            given(timeChangeRepository.findWithTutoringById(90L)).willReturn(Optional.of(change));
        }

        @Test
        @DisplayName("저장 전 정규 회차면 바뀐 시각의 예정 행을 만들고 APPLIED, 공유 기록은 보냄으로 바꾼다")
        void 정규_회차_반영() {
            // given
            LessonSlot lesson = planned(LESSON_DATE, 18, 0, 19, 30);
            given(schedule.getId()).willReturn(SCHEDULE_ID);
            given(tutoringRepository.findByIdForUpdate(TUTORING_ID)).willReturn(Optional.of(tutoring));
            given(lessonCalendar.findLesson(tutoring, REF)).willReturn(Optional.of(lesson));
            given(lessonCalendar.findTeacherLessonsOn(TEACHER_ID, LESSON_DATE)).willReturn(List.of(lesson));
            given(tutoringScheduleRepository.getReferenceById(SCHEDULE_ID)).willReturn(schedule);
            given(sessionRepository.save(any(Session.class))).willAnswer(invocation -> {
                Session session = invocation.getArgument(0);
                ReflectionTestUtils.setField(session, "id", 600L);
                return session;
            });

            // when
            TimeChangeResponse response = service.apply(TEACHER_ID, 90L);

            // then
            ArgumentCaptor<Session> saved = ArgumentCaptor.forClass(Session.class);
            then(sessionRepository).should().save(saved.capture());
            Session session = saved.getValue();
            assertThat(session.getSessionType()).isEqualTo(SessionType.REGULAR);
            assertThat(session.getStatus()).isEqualTo(SessionStatus.SCHEDULED);
            assertThat(session.getSessionDate()).isEqualTo(LESSON_DATE);
            assertThat(session.getOriginalDate()).isEqualTo(LESSON_DATE);
            assertThat(session.getStartTime()).isEqualTo(LocalTime.of(19, 0));
            assertThat(session.getEndTime()).isEqualTo(LocalTime.of(20, 30));
            assertThat(session.getTimeChangedAt()).isEqualTo(NOW);
            assertThat(response.status()).isEqualTo(TimeChangeStatus.APPLIED);
            assertThat(response.sessionId()).isEqualTo(600L);
            then(participantRepository).shouldHaveNoInteractions();
            then(linkShareRecorder).should().markSentByTeacher(ShareKind.TIME_CHANGE, ShareSourceType.TIME_CHANGE,
                    90L, NOW);
        }

        @Test
        @DisplayName("그사이 기록한 회차면 반영하지 않고 요청을 CANCELED로 남긴 채 SESSION409_4")
        void 재검사_실패() {
            // given
            LessonSlot recorded = new LessonSlot(TUTORING_ID, 500L, SCHEDULE_ID, LESSON_DATE, LESSON_DATE,
                    LocalTime.of(18, 0), LocalTime.of(19, 30), SessionType.REGULAR, SessionStatus.COMPLETED, true,
                    3L, false);
            given(schedule.getId()).willReturn(SCHEDULE_ID);
            given(tutoringRepository.findByIdForUpdate(TUTORING_ID)).willReturn(Optional.of(tutoring));
            given(lessonCalendar.findLesson(tutoring, REF)).willReturn(Optional.of(recorded));

            // when & then
            assertThatThrownBy(() -> service.apply(TEACHER_ID, 90L))
                    .extracting("errorCode").isEqualTo(SessionErrorCode.NOT_CHANGEABLE_LESSON);
            assertThat(change.getStatus()).isEqualTo(TimeChangeStatus.CANCELED);
            then(sessionRepository).should(never()).save(any());
            then(linkShareRecorder).shouldHaveNoInteractions();
        }

        @Test
        @DisplayName("웹훅이 먼저 반영한 요청이면 다시 반영하지 않고 반영된 결과를 돌려준다")
        void 이미_반영됨() {
            // given
            change.apply(null, NOW);

            // when
            TimeChangeResponse response = service.apply(TEACHER_ID, 90L);

            // then
            assertThat(response.status()).isEqualTo(TimeChangeStatus.APPLIED);
            then(sessionRepository).shouldHaveNoInteractions();
            then(linkShareRecorder).shouldHaveNoInteractions();
        }

        @Test
        @DisplayName("웹훅으로 보낸 것이 확인되면 선생님 확인 없이 회차에 반영한다")
        void 웹훅_반영() {
            // given
            LessonSlot lesson = planned(LESSON_DATE, 18, 0, 19, 30);
            given(schedule.getId()).willReturn(SCHEDULE_ID);
            given(tutoringRepository.findByIdForUpdate(TUTORING_ID)).willReturn(Optional.of(tutoring));
            given(lessonCalendar.findLesson(tutoring, REF)).willReturn(Optional.of(lesson));
            given(lessonCalendar.findTeacherLessonsOn(TEACHER_ID, LESSON_DATE)).willReturn(List.of(lesson));
            given(tutoringScheduleRepository.getReferenceById(SCHEDULE_ID)).willReturn(schedule);
            given(sessionRepository.save(any(Session.class))).willAnswer(invocation -> invocation.getArgument(0));

            // when
            service.applyBySent(90L);

            // then
            assertThat(change.getStatus()).isEqualTo(TimeChangeStatus.APPLIED);
            then(sessionRepository).should().save(any(Session.class));
        }

        @Test
        @DisplayName("웹훅 반영 때 재검사에 걸리면 예외 없이 요청을 CANCELED로 남긴다")
        void 웹훅_재검사_실패() {
            // given
            LessonSlot recorded = new LessonSlot(TUTORING_ID, 500L, SCHEDULE_ID, LESSON_DATE, LESSON_DATE,
                    LocalTime.of(18, 0), LocalTime.of(19, 30), SessionType.REGULAR, SessionStatus.COMPLETED, true,
                    3L, false);
            given(schedule.getId()).willReturn(SCHEDULE_ID);
            given(tutoringRepository.findByIdForUpdate(TUTORING_ID)).willReturn(Optional.of(tutoring));
            given(lessonCalendar.findLesson(tutoring, REF)).willReturn(Optional.of(recorded));

            // when
            service.applyBySent(90L);

            // then
            assertThat(change.getStatus()).isEqualTo(TimeChangeStatus.CANCELED);
            then(sessionRepository).should(never()).save(any());
        }

        @Test
        @DisplayName("취소된 요청은 SESSION409_7, 남의 요청은 SESSION404_2")
        void 처리됨_남의_요청() {
            // given
            change.cancel();

            // when & then
            assertThatThrownBy(() -> service.apply(TEACHER_ID, 90L))
                    .extracting("errorCode").isEqualTo(SessionErrorCode.TIME_CHANGE_NOT_REQUESTED);
            assertThatThrownBy(() -> service.apply(2L, 90L))
                    .extracting("errorCode").isEqualTo(SessionErrorCode.TIME_CHANGE_NOT_FOUND);
        }
    }

    @Test
    @DisplayName("저장된 회차의 시각만 바꾸면 timeChangedAt이 남고 계산기 회차도 '시간 변경'이 된다")
    void 저장_회차_시각_변경() {
        // given
        Session makeup = Session.scheduleMakeup(tutoring, LESSON_DATE, LocalTime.of(17, 0), LocalTime.of(18, 0));

        // when
        makeup.changeTime(LocalTime.of(19, 0), LocalTime.of(20, 0), NOW);

        // then
        LessonSlot slot = LessonSlot.stored(makeup);
        assertThat(slot.startTime()).isEqualTo(LocalTime.of(19, 0));
        assertThat(slot.timeChanged()).isTrue();
        assertThat(slot.sessionType()).isEqualTo(SessionType.MAKEUP);
    }
}
