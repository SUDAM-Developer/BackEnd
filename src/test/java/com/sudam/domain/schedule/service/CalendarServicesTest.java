package com.sudam.domain.schedule.service;

import com.sudam.domain.participant.entity.Participant;
import com.sudam.domain.participant.enums.ParticipantLabel;
import com.sudam.domain.participant.exception.ParticipantException;
import com.sudam.domain.participant.exception.code.ParticipantErrorCode;
import com.sudam.domain.participant.repository.ParticipantRepository;
import com.sudam.domain.participant.service.LinkTokenGenerator;
import com.sudam.domain.participant.service.ParticipantLinkService;
import com.sudam.domain.payment.PaymentFixtures;
import com.sudam.domain.push.service.PushNotificationService;
import com.sudam.domain.schedule.dto.response.CalendarSubscriptionResponse;
import com.sudam.domain.schedule.entity.CalendarSubscription;
import com.sudam.domain.schedule.entity.TeacherEvent;
import com.sudam.domain.schedule.enums.CalendarOwnerType;
import com.sudam.domain.schedule.enums.EventCategory;
import com.sudam.domain.schedule.exception.ScheduleException;
import com.sudam.domain.schedule.exception.code.ScheduleErrorCode;
import com.sudam.domain.schedule.repository.CalendarSubscriptionRepository;
import com.sudam.domain.schedule.repository.TeacherEventRepository;
import com.sudam.domain.session.enums.SessionStatus;
import com.sudam.domain.session.enums.SessionType;
import com.sudam.domain.session.service.LessonCalendar;
import com.sudam.domain.session.service.LessonSlot;
import com.sudam.domain.share.repository.LinkShareRepository;
import com.sudam.domain.tutoring.entity.Tutoring;
import com.sudam.domain.tutoring.enums.TutoringStatus;
import com.sudam.domain.tutoring.repository.TutoringRepository;
import com.sudam.domain.user.entity.TeacherProfile;
import com.sudam.domain.user.enums.Subject;
import com.sudam.domain.user.repository.TeacherProfileRepository;
import org.junit.jupiter.api.BeforeEach;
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
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;

@ExtendWith(MockitoExtension.class)
@DisplayName("캘린더 구독 주소 · ICS 피드")
class CalendarServicesTest {

    private static final Long TEACHER_ID = 1L;
    private static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");
    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 14, 15, 0);
    private static final LocalDate TODAY = NOW.toLocalDate();

    @Mock private CalendarSubscriptionRepository subscriptionRepository;
    @Mock private TeacherProfileRepository teacherProfileRepository;
    @Mock private LinkTokenGenerator tokenGenerator;
    @Mock private PushNotificationService pushNotificationService;
    @Mock private TutoringRepository tutoringRepository;
    @Mock private TeacherEventRepository eventRepository;
    @Mock private LessonCalendar lessonCalendar;
    @Mock private ParticipantRepository participantRepository;
    @Mock private ParticipantLinkService participantLinkService;
    @Mock private LinkShareRepository linkShareRepository;

    private Clock clock;
    private TeacherProfile teacher;

    @BeforeEach
    void setUp() {
        clock = Clock.fixed(NOW.atZone(SEOUL).toInstant(), SEOUL);
        teacher = PaymentFixtures.teacher(TEACHER_ID, "한서윤");
    }

    @Nested
    @DisplayName("구독 주소")
    class Subscription {

        private CalendarSubscriptionService service;

        @BeforeEach
        void setUp() {
            service = new CalendarSubscriptionService(subscriptionRepository, teacherProfileRepository,
                    participantRepository, participantLinkService, tokenGenerator, clock, "https://api.sudam.app/");
            lenient().when(teacherProfileRepository.findByIdForUpdate(TEACHER_ID)).thenReturn(Optional.of(teacher));
        }

        @Test
        @DisplayName("학부모 링크로 처음 누르면 참여자 행을 잠근 뒤 PARTICIPANT 주소를 발급하고, 초대 수락은 하지 않는다")
        void 학부모_처음_발급() {
            // given
            Participant mother = mother();
            given(participantLinkService.resolveParent("link")).willReturn(mother);
            given(participantRepository.findByIdForUpdate(41L)).willReturn(Optional.of(mother));
            given(subscriptionRepository.findByOwnerTypeAndParticipantIdAndRevokedAtIsNull(
                    CalendarOwnerType.PARTICIPANT, 41L)).willReturn(Optional.empty());
            given(tokenGenerator.generate()).willReturn("ptok");
            given(subscriptionRepository.save(any(CalendarSubscription.class)))
                    .willAnswer(invocation -> invocation.getArgument(0));

            // when
            CalendarSubscriptionResponse response = service.currentForParent("link");

            // then
            assertThat(response.feedUrl()).isEqualTo("https://api.sudam.app/cal/ptok.ics");
            assertThat(response.webcalUrl()).isEqualTo("webcal://api.sudam.app/cal/ptok.ics");
            assertThat(response.issuedAt()).isEqualTo(NOW);
            var saved = org.mockito.ArgumentCaptor.forClass(CalendarSubscription.class);
            then(subscriptionRepository).should().save(saved.capture());
            assertThat(saved.getValue().getOwnerType()).isEqualTo(CalendarOwnerType.PARTICIPANT);
            assertThat(saved.getValue().getParticipant()).isSameAs(mother);
            assertThat(saved.getValue().getTeacher()).isNull();
            then(participantLinkService).should(never()).acceptInvite(any());
        }

        @Test
        @DisplayName("학부모의 살아 있는 주소가 있으면 그대로 준다")
        void 학부모_기존_주소() {
            // given
            Participant mother = mother();
            given(participantLinkService.resolveParent("link")).willReturn(mother);
            given(participantRepository.findByIdForUpdate(41L)).willReturn(Optional.of(mother));
            given(subscriptionRepository.findByOwnerTypeAndParticipantIdAndRevokedAtIsNull(
                    CalendarOwnerType.PARTICIPANT, 41L))
                    .willReturn(Optional.of(CalendarSubscription.forParticipant(mother, "ptok_old", NOW.minusDays(2))));

            // when
            CalendarSubscriptionResponse response = service.currentForParent("link");

            // then
            assertThat(response.feedUrl()).endsWith("/cal/ptok_old.ics");
            then(subscriptionRepository).should(never()).save(any());
        }

        @Test
        @DisplayName("학부모 링크가 올바르지 않으면 PARTICIPANT404_1이고 주소를 만들지 않는다")
        void 학부모_링크_무효() {
            // given
            given(participantLinkService.resolveParent("bad"))
                    .willThrow(new ParticipantException(ParticipantErrorCode.LINK_NOT_FOUND));

            // when & then
            assertThatThrownBy(() -> service.currentForParent("bad"))
                    .isInstanceOf(ParticipantException.class)
                    .extracting("errorCode").isEqualTo(ParticipantErrorCode.LINK_NOT_FOUND);
            then(subscriptionRepository).should(never()).save(any());
        }

        @Test
        @DisplayName("참여자 구독 폐기는 지금 시각으로 살아 있는 주소를 닫는다")
        void 참여자_구독_폐기() {
            // given
            given(subscriptionRepository.revokeAllByParticipantId(41L, NOW)).willReturn(1);

            // when & then
            assertThat(service.revokeForParticipant(41L)).isEqualTo(1);
        }

        @Test
        @DisplayName("살아 있는 주소가 없으면 새로 발급하고 https · webcal · 구글 주소를 준다")
        void 처음_발급() {
            // given
            given(subscriptionRepository.findByOwnerTypeAndTeacherIdAndRevokedAtIsNull(CalendarOwnerType.TEACHER,
                    TEACHER_ID)).willReturn(Optional.empty());
            given(tokenGenerator.generate()).willReturn("tok_abc");
            given(subscriptionRepository.save(any(CalendarSubscription.class)))
                    .willAnswer(invocation -> invocation.getArgument(0));

            // when
            CalendarSubscriptionResponse response = service.current(TEACHER_ID);

            // then
            assertThat(response.feedUrl()).isEqualTo("https://api.sudam.app/cal/tok_abc.ics");
            assertThat(response.webcalUrl()).isEqualTo("webcal://api.sudam.app/cal/tok_abc.ics");
            assertThat(response.googleUrl()).isEqualTo(
                    "https://calendar.google.com/calendar/r?cid=webcal%3A%2F%2Fapi.sudam.app%2Fcal%2Ftok_abc.ics");
            assertThat(response.issuedAt()).isEqualTo(NOW);
        }

        @Test
        @DisplayName("살아 있는 주소가 있으면 그대로 준다")
        void 기존_주소() {
            // given
            CalendarSubscription existing = CalendarSubscription.forTeacher(teacher, "tok_old", NOW.minusDays(3));
            given(subscriptionRepository.findByOwnerTypeAndTeacherIdAndRevokedAtIsNull(CalendarOwnerType.TEACHER,
                    TEACHER_ID)).willReturn(Optional.of(existing));

            // when
            CalendarSubscriptionResponse response = service.current(TEACHER_ID);

            // then
            assertThat(response.feedUrl()).endsWith("/cal/tok_old.ics");
            then(subscriptionRepository).should(never()).save(any());
        }

        @Test
        @DisplayName("재발급은 이전 주소를 폐기해 먼저 반영한 뒤 새 주소를 만든다")
        void 재발급() {
            // given
            CalendarSubscription existing = CalendarSubscription.forTeacher(teacher, "tok_old", NOW.minusDays(3));
            given(subscriptionRepository.findByOwnerTypeAndTeacherIdAndRevokedAtIsNull(CalendarOwnerType.TEACHER,
                    TEACHER_ID)).willReturn(Optional.of(existing));
            given(tokenGenerator.generate()).willReturn("tok_new");
            given(subscriptionRepository.save(any(CalendarSubscription.class)))
                    .willAnswer(invocation -> invocation.getArgument(0));

            // when
            CalendarSubscriptionResponse response = service.reissue(TEACHER_ID);

            // then
            assertThat(existing.getRevokedAt()).isEqualTo(NOW);
            assertThat(response.feedUrl()).endsWith("/cal/tok_new.ics");
            var order = inOrder(subscriptionRepository);
            order.verify(subscriptionRepository).flush();
            order.verify(subscriptionRepository).save(any(CalendarSubscription.class));
        }
    }

    @Nested
    @DisplayName("ICS 피드")
    class Feed {

        private CalendarFeedService service;
        private Tutoring seoa;

        @BeforeEach
        void setUp() {
            // 학부모 링크 열림 판단은 실제 규칙으로 확인한다.
            service = new CalendarFeedService(subscriptionRepository, tutoringRepository, eventRepository,
                    lessonCalendar, new ParticipantLinkService(participantRepository, linkShareRepository,
                            pushNotificationService, clock),
                    clock);
            seoa = Tutoring.builder().teacher(teacher).subjects(List.of(Subject.ENGLISH)).studentName("윤서아")
                    .gradeLevel(8).gradeSchoolYear(2026).build();
            ReflectionTestUtils.setField(seoa, "id", 31L);
        }

        private LessonSlot slot(Long sessionId, Long scheduleId, LocalDate date, LocalTime start, LocalTime end,
                                SessionType type, SessionStatus status) {
            return new LessonSlot(31L, sessionId, scheduleId, date, date, start, end, type, status, null, null, false);
        }

        @Test
        @DisplayName("과거 4주 ~ 미래 8주 수업(휴강 · 보강 표시)과 일정을 담고 메모는 넣지 않는다. 가져간 시각을 남긴다")
        void 피드() {
            // given
            CalendarSubscription subscription = CalendarSubscription.forTeacher(teacher, "tok", NOW.minusDays(1));
            given(subscriptionRepository.findByToken("tok")).willReturn(Optional.of(subscription));
            given(tutoringRepository.findAllByTeacherIdAndStatusAndDeletedAtIsNullOrderById(TEACHER_ID,
                    TutoringStatus.ACTIVE)).willReturn(List.of(seoa));
            given(lessonCalendar.lessonsOf(List.of(seoa), TODAY.minusWeeks(4), TODAY.plusWeeks(8))).willReturn(List.of(
                    slot(null, 7L, TODAY, LocalTime.of(18, 0), LocalTime.of(19, 30), SessionType.REGULAR,
                            SessionStatus.SCHEDULED),
                    slot(301L, 7L, TODAY.plusDays(7), LocalTime.of(23, 0), LocalTime.of(0, 30), SessionType.REGULAR,
                            SessionStatus.CANCELED),
                    slot(302L, null, TODAY.plusDays(9), LocalTime.of(17, 0), LocalTime.of(18, 0), SessionType.MAKEUP,
                            SessionStatus.SCHEDULED)));
            TeacherEvent exam = TeacherEvent.create(teacher, seoa, EventCategory.EXAM, null, TODAY.plusDays(3),
                    "비밀 메모", true);
            ReflectionTestUtils.setField(exam, "id", 70L);
            TeacherEvent etc = TeacherEvent.create(teacher, seoa, EventCategory.ETC, "비밀 기타", TODAY.plusDays(4),
                    null, true);
            ReflectionTestUtils.setField(etc, "id", 71L);
            given(eventRepository.findActiveIn(TEACHER_ID, TODAY.minusWeeks(4), TODAY.plusWeeks(8), null))
                    .willReturn(List.of(exam, etc));

            // when
            String ics = service.feed("tok");

            // then
            assertThat(ics).startsWith("BEGIN:VCALENDAR\r\n").endsWith("END:VCALENDAR\r\n");
            assertThat(ics).contains(
                    "UID:lesson-31-r7-2026-12-14@sudam.app",
                    "DTSTART;TZID=Asia/Seoul:20261214T180000",
                    "DTEND;TZID=Asia/Seoul:20261214T193000",
                    "SUMMARY:서아 영어 수업",
                    "SUMMARY:[휴강] 서아 영어 수업",
                    "DTEND;TZID=Asia/Seoul:20261222T003000",
                    "UID:lesson-31-s302@sudam.app",
                    "SUMMARY:[보강] 서아 영어 수업",
                    "UID:event-70@sudam.app",
                    "DTSTART;VALUE=DATE:20261217",
                    "DTEND;VALUE=DATE:20261218",
                    "SUMMARY:학교 시험 · 서아",
                    "SUMMARY:기타 · 서아");
            assertThat(ics).doesNotContain("비밀 메모").doesNotContain("비밀 기타").doesNotContain("윤서아");
            assertThat(subscription.getLastFetchedAt()).isEqualTo(NOW);
        }

        @Test
        @DisplayName("학부모 피드는 그 과외의 수업과 공유 일정만 담고, 수업 제목은 선생님 피드와 같으며 메모는 없다")
        void 학부모_피드() {
            // given
            Participant mother = Participant.createParent(seoa, ParticipantLabel.MOTHER, "01000000002");
            CalendarSubscription subscription = CalendarSubscription.forParticipant(mother, "ptok", NOW.minusDays(1));
            given(subscriptionRepository.findByToken("ptok")).willReturn(Optional.of(subscription));
            given(lessonCalendar.lessonsOf(List.of(seoa), TODAY.minusWeeks(4), TODAY.plusWeeks(8))).willReturn(List.of(
                    slot(null, 7L, TODAY, LocalTime.of(18, 0), LocalTime.of(19, 30), SessionType.REGULAR,
                            SessionStatus.SCHEDULED),
                    slot(301L, 7L, TODAY.plusDays(7), LocalTime.of(18, 0), LocalTime.of(19, 30),
                            SessionType.REGULAR, SessionStatus.CANCELED),
                    slot(302L, null, TODAY.plusDays(9), LocalTime.of(17, 0), LocalTime.of(18, 0), SessionType.MAKEUP,
                            SessionStatus.SCHEDULED)));
            TeacherEvent exam = TeacherEvent.create(teacher, seoa, EventCategory.EXAM, null, TODAY.plusDays(3),
                    "비밀 메모", true);
            ReflectionTestUtils.setField(exam, "id", 70L);
            TeacherEvent etc = TeacherEvent.create(teacher, seoa, EventCategory.ETC, "비밀 기타", TODAY.plusDays(4),
                    null, true);
            ReflectionTestUtils.setField(etc, "id", 71L);
            given(eventRepository.findSharedIn(31L, TODAY.minusWeeks(4), TODAY.plusWeeks(8)))
                    .willReturn(List.of(exam, etc));

            // when
            String ics = service.feed("ptok");

            // then
            assertThat(ics).contains(
                    "UID:lesson-31-r7-2026-12-14@sudam.app",
                    "SUMMARY:서아 영어 수업",
                    "SUMMARY:[휴강] 서아 영어 수업",
                    "SUMMARY:[보강] 서아 영어 수업",
                    "UID:event-70@sudam.app",
                    "DTSTART;VALUE=DATE:20261217",
                    "SUMMARY:학교 시험 · 서아",
                    "SUMMARY:기타 · 서아");
            assertThat(ics).doesNotContain("(수담)").doesNotContain("윤서아").doesNotContain("비밀 메모")
                    .doesNotContain("비밀 기타");
            assertThat(subscription.getLastFetchedAt()).isEqualTo(NOW);
            then(tutoringRepository).shouldHaveNoInteractions();
            then(eventRepository).should(never()).findActiveIn(any(), any(), any(), any());
        }

        @Test
        @DisplayName("종료한 과외의 학부모 피드는 지금 이후 수업 · 일정을 뺀다")
        void 종료_과외_학부모_피드() {
            // given
            seoa.end(NOW.minusDays(1));
            Participant mother = Participant.createParent(seoa, ParticipantLabel.MOTHER, "01000000002");
            mother.expireLinkAt(NOW.plusDays(29));
            given(subscriptionRepository.findByToken("ptok"))
                    .willReturn(Optional.of(CalendarSubscription.forParticipant(mother, "ptok", NOW.minusDays(5))));
            given(lessonCalendar.lessonsOf(List.of(seoa), TODAY.minusWeeks(4), TODAY)).willReturn(List.of(
                    slot(300L, 7L, TODAY.minusDays(7), LocalTime.of(18, 0), LocalTime.of(19, 30),
                            SessionType.REGULAR, SessionStatus.COMPLETED),
                    slot(303L, null, TODAY, LocalTime.of(18, 0), LocalTime.of(19, 0), SessionType.MAKEUP,
                            SessionStatus.SCHEDULED)));
            TeacherEvent past = TeacherEvent.create(teacher, seoa, EventCategory.CONSULT, null, TODAY.minusDays(2), null,
                    true);
            ReflectionTestUtils.setField(past, "id", 71L);
            given(eventRepository.findSharedIn(31L, TODAY.minusWeeks(4), TODAY)).willReturn(List.of(past));

            // when
            String ics = service.feed("ptok");

            // then — 오늘 18:00 보강은 아직 시작 전이라 뺀다
            assertThat(ics).contains("UID:lesson-31-r7-2026-12-07@sudam.app", "UID:event-71@sudam.app")
                    .doesNotContain("lesson-31-s303");
        }

        @Test
        @DisplayName("학부모 링크가 만료 · 삭제되면 구독이 살아 있어도 SCHEDULE404_4")
        void 학부모_링크가_닫히면_404() {
            // given
            Participant expired = Participant.createParent(seoa, ParticipantLabel.MOTHER, "01000000002");
            expired.expireLinkAt(NOW.minusMinutes(1));
            Participant removed = Participant.createParent(seoa, ParticipantLabel.FATHER, "01000000003");
            removed.remove(NOW.minusDays(1));
            given(subscriptionRepository.findByToken("expired"))
                    .willReturn(Optional.of(CalendarSubscription.forParticipant(expired, "expired", NOW.minusDays(9))));
            given(subscriptionRepository.findByToken("removed"))
                    .willReturn(Optional.of(CalendarSubscription.forParticipant(removed, "removed", NOW.minusDays(9))));

            // when & then
            assertThatThrownBy(() -> service.feed("expired"))
                    .extracting("errorCode").isEqualTo(ScheduleErrorCode.CALENDAR_NOT_FOUND);
            assertThatThrownBy(() -> service.feed("removed"))
                    .extracting("errorCode").isEqualTo(ScheduleErrorCode.CALENDAR_NOT_FOUND);
        }

        @Test
        @DisplayName("선생님이 탈퇴했으면 학부모 구독이 살아 있어도 SCHEDULE404_4")
        void 선생님_탈퇴면_404() {
            // given
            Participant mother = Participant.createParent(seoa, ParticipantLabel.MOTHER, "01000000002");
            teacher.getUser().withdraw();
            given(subscriptionRepository.findByToken("withdrawn"))
                    .willReturn(Optional.of(CalendarSubscription.forParticipant(mother, "withdrawn", NOW.minusDays(9))));

            // when & then
            assertThatThrownBy(() -> service.feed("withdrawn"))
                    .extracting("errorCode").isEqualTo(ScheduleErrorCode.CALENDAR_NOT_FOUND);
        }

        @Test
        @DisplayName("없거나 폐기된 토큰은 SCHEDULE404_4")
        void 폐기된_토큰() {
            // given
            CalendarSubscription revoked = CalendarSubscription.forTeacher(teacher, "old", NOW.minusDays(1));
            revoked.revoke(NOW);
            given(subscriptionRepository.findByToken("old")).willReturn(Optional.of(revoked));
            given(subscriptionRepository.findByToken("nope")).willReturn(Optional.empty());

            // when & then
            assertThatThrownBy(() -> service.feed("old")).isInstanceOf(ScheduleException.class)
                    .extracting("errorCode").isEqualTo(ScheduleErrorCode.CALENDAR_NOT_FOUND);
            assertThatThrownBy(() -> service.feed("nope"))
                    .extracting("errorCode").isEqualTo(ScheduleErrorCode.CALENDAR_NOT_FOUND);
        }
    }

    private Participant mother() {
        Tutoring tutoring = Tutoring.builder().teacher(teacher).subjects(List.of(Subject.ENGLISH))
                .studentName("윤서아").gradeLevel(8).gradeSchoolYear(2026).build();
        Participant mother = Participant.createParent(tutoring, ParticipantLabel.MOTHER, "01000000002");
        ReflectionTestUtils.setField(mother, "id", 41L);
        return mother;
    }

    @Test
    @DisplayName("이름은 세 글자 이상이면 성을 빼고, 두 글자 이하는 그대로 둔다")
    void 이름() {
        assertThat(CalendarFeedService.givenName("윤서아")).isEqualTo("서아");
        assertThat(CalendarFeedService.givenName("남궁민수")).isEqualTo("궁민수");
        assertThat(CalendarFeedService.givenName("이준")).isEqualTo("이준");
    }

    @Test
    @DisplayName("ICS 글자는 쉼표 · 세미콜론 · 줄바꿈을 이스케이프하고, 75바이트를 넘는 줄은 한글 중간을 자르지 않고 접는다")
    void ICS_글자() {
        assertThat(IcsWriter.escape("a,b;c\nd\\")).isEqualTo("a\\,b\\;c\\nd\\\\");
        String folded = IcsWriter.fold("SUMMARY:" + "가".repeat(40));
        assertThat(folded).contains("\r\n ");
        for (String part : folded.split("\r\n")) {
            assertThat(part.getBytes(java.nio.charset.StandardCharsets.UTF_8).length).isLessThanOrEqualTo(75);
        }
        assertThat(folded.replace("\r\n ", "")).isEqualTo("SUMMARY:" + "가".repeat(40));
    }
}
