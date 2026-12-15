package com.sudam.domain.tutoring.service;

import com.sudam.domain.participant.entity.Participant;
import com.sudam.domain.participant.enums.ParticipantLabel;
import com.sudam.domain.participant.enums.ParticipantRole;
import com.sudam.domain.participant.exception.ParticipantException;
import com.sudam.domain.participant.exception.code.ParticipantErrorCode;
import com.sudam.domain.participant.repository.ParticipantRepository;
import com.sudam.domain.participant.service.ParticipantLinkService;
import com.sudam.domain.schedule.entity.TeacherEvent;
import com.sudam.domain.schedule.enums.EventCategory;
import com.sudam.domain.schedule.repository.TeacherEventRepository;
import com.sudam.domain.session.enums.SessionStatus;
import com.sudam.domain.session.enums.SessionType;
import com.sudam.domain.session.service.CycleTimeline;
import com.sudam.domain.session.service.LessonCalendar;
import com.sudam.domain.session.service.LessonSlot;
import com.sudam.domain.tutoring.dto.response.ParentTutoringResponse;
import com.sudam.domain.tutoring.entity.Textbook;
import com.sudam.domain.tutoring.entity.Tutoring;
import com.sudam.domain.tutoring.entity.TutoringPolicy;
import com.sudam.domain.tutoring.entity.TutoringSchedule;
import com.sudam.domain.tutoring.enums.PaymentTiming;
import com.sudam.domain.tutoring.enums.ProgressUnit;
import com.sudam.domain.tutoring.enums.TutoringStatus;
import com.sudam.domain.tutoring.enums.UpcomingType;
import com.sudam.domain.tutoring.repository.TextbookRepository;
import com.sudam.domain.tutoring.repository.TutoringPolicyRepository;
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
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.InOrder;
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
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;

@ExtendWith(MockitoExtension.class)
@DisplayName("ParentTutoringService 학부모 링크로 수업 계획서 · 과외 안내 열기")
class ParentTutoringServiceTest {

    private static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");
    // 2026-12-14(월) 15:00
    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 14, 15, 0);
    private static final LocalDate TODAY = NOW.toLocalDate();
    private static final String TOKEN = "mother-token";
    private static final Long TUTORING_ID = 10L;
    private static final int SEARCH_DAYS = 56;

    @Mock private ParticipantLinkService participantLinkService;
    @Mock private ParticipantRepository participantRepository;
    @Mock private TutoringScheduleRepository tutoringScheduleRepository;
    @Mock private TextbookRepository textbookRepository;
    @Mock private TutoringPolicyRepository tutoringPolicyRepository;
    @Mock private LessonCalendar lessonCalendar;
    @Mock private TeacherEventRepository teacherEventRepository;

    private ParentTutoringService parentTutoringService;
    private Tutoring tutoring;
    private Participant parent;

    @BeforeEach
    void setUp() {
        parentTutoringService = new ParentTutoringService(participantLinkService, participantRepository,
                tutoringScheduleRepository, textbookRepository, tutoringPolicyRepository, lessonCalendar,
                teacherEventRepository, Clock.fixed(NOW.atZone(SEOUL).toInstant(), SEOUL));
        tutoring = tutoring(10, TODAY);
        parent = withId(Participant.createParent(tutoring, ParticipantLabel.MOTHER, "01000000002"), 31L);
    }

    @Test
    @DisplayName("열면 초대를 수락한 뒤 선생님 · 과목 · 학생 이름, 일정 · 교재 · 정산 방식을 금액 없이 돌려준다")
    void 열면_초대_수락_후_과외_안내를_돌려준다() {
        // given
        givenTutoringData(null);
        givenLessons(TODAY, List.of(slot(LocalDate.of(2026, 12, 15), 18, SessionStatus.SCHEDULED)));

        // when
        ParentTutoringResponse response = parentTutoringService.get(TOKEN);

        // then
        InOrder order = inOrder(participantLinkService);
        order.verify(participantLinkService).resolveParent(TOKEN);
        order.verify(participantLinkService).acceptInvite(parent);
        assertThat(response.tutoringStatus()).isEqualTo(TutoringStatus.ACTIVE);
        assertThat(response.header()).isEqualTo(new ParentTutoringResponse.Header("한서윤", "영어", "윤서아"));
        assertThat(response.plan()).isNull();
        assertThat(response.info().schedules()).containsExactly(
                new ParentTutoringResponse.Schedule(1, LocalTime.of(18, 0), LocalTime.of(20, 0)),
                new ParentTutoringResponse.Schedule(4, LocalTime.of(18, 0), LocalTime.of(20, 0)));
        assertThat(response.info().textbooks()).containsExactly(new ParentTutoringResponse.TextbookItem("수능특강"));
        assertThat(response.info().settlementSessionCount()).isEqualTo(8);
        assertThat(response.info().paymentTiming()).isEqualTo(PaymentTiming.PREPAID);
    }

    @Test
    @DisplayName("다가오는 수업이 과외의 맨 첫 회차면 FIRST_LESSON이다")
    void 첫_수업_전이면_FIRST_LESSON() {
        // given
        givenTutoringData(null);
        givenLessons(TODAY, List.of(slot(LocalDate.of(2026, 12, 15), 18, SessionStatus.SCHEDULED)));

        // when
        ParentTutoringResponse response = parentTutoringService.get(TOKEN);

        // then
        assertThat(response.upcoming()).containsExactly(new ParentTutoringResponse.Upcoming(
                UpcomingType.FIRST_LESSON, LocalDate.of(2026, 12, 15), LocalTime.of(18, 0)));
    }

    @Test
    @DisplayName("첫 회차가 이미 지났으면 다가오는 수업은 NEXT_LESSON이다")
    void 첫_수업이_지나면_NEXT_LESSON() {
        // given
        LocalDate created = LocalDate.of(2026, 12, 1);
        ReflectionTestUtils.setField(tutoring, "createdAt", created.atTime(10, 0));
        givenTutoringData(null);
        givenLessons(TODAY, List.of(slot(LocalDate.of(2026, 12, 15), 18, SessionStatus.SCHEDULED)));
        givenLessons(created, List.of(slot(LocalDate.of(2026, 12, 8), 18, SessionStatus.COMPLETED),
                slot(LocalDate.of(2026, 12, 15), 18, SessionStatus.SCHEDULED)));

        // when
        ParentTutoringResponse response = parentTutoringService.get(TOKEN);

        // then
        assertThat(response.upcoming()).containsExactly(new ParentTutoringResponse.Upcoming(
                UpcomingType.NEXT_LESSON, LocalDate.of(2026, 12, 15), LocalTime.of(18, 0)));
    }

    @Test
    @DisplayName("오늘 이미 시작한 수업은 다가오는 수업으로 치지 않는다")
    void 오늘_이미_시작한_수업은_건너뛴다() {
        // given
        givenTutoringData(null);
        givenLessons(TODAY, List.of(slot(TODAY, 14, SessionStatus.SCHEDULED),
                slot(LocalDate.of(2026, 12, 21), 14, SessionStatus.SCHEDULED)));

        // when
        ParentTutoringResponse response = parentTutoringService.get(TOKEN);

        // then — 맨 첫 회차는 오늘 14:00이라 12-21은 다음 수업이다
        assertThat(response.upcoming()).containsExactly(new ParentTutoringResponse.Upcoming(
                UpcomingType.NEXT_LESSON, LocalDate.of(2026, 12, 21), LocalTime.of(14, 0)));
    }

    @Test
    @DisplayName("휴강 회차는 다가오는 수업 · 첫 회차 판정에서 모두 빠진다")
    void 휴강_회차는_다가오는_수업에서_빠진다() {
        // given
        givenTutoringData(null);
        givenLessons(TODAY, List.of(slot(LocalDate.of(2026, 12, 15), 18, SessionStatus.CANCELED),
                slot(LocalDate.of(2026, 12, 22), 18, SessionStatus.SCHEDULED)));

        // when
        ParentTutoringResponse response = parentTutoringService.get(TOKEN);

        // then
        assertThat(response.upcoming()).containsExactly(new ParentTutoringResponse.Upcoming(
                UpcomingType.FIRST_LESSON, LocalDate.of(2026, 12, 22), LocalTime.of(18, 0)));
    }

    @Test
    @DisplayName("종료한 과외도 열리고, 종료 전에 저장한 미래 보강 회차가 있어도 다가오는 수업은 빈 배열이다")
    void 종료_과외는_다가오는_수업이_비어있다() {
        // given — lessonsOf는 저장 행을 과외 기간과 상관없이 돌려준다
        tutoring.end(NOW.minusDays(3));
        givenTutoringData(null);
        lenient().when(lessonCalendar.lessonsOf(any(), any(), any()))
                .thenReturn(List.of(slot(LocalDate.of(2026, 12, 20), 18, SessionStatus.SCHEDULED)));

        // when
        ParentTutoringResponse response = parentTutoringService.get(TOKEN);

        // then
        assertThat(response.tutoringStatus()).isEqualTo(TutoringStatus.ENDED);
        assertThat(response.upcoming()).isEmpty();
    }

    @Test
    @DisplayName("공유 일정은 오늘부터 8주 범위로 찾아 다가오는 수업과 날짜 순으로 섞고, 같은 날이면 수업이 먼저다")
    void 공유_일정을_다가오는_수업과_날짜_순으로_섞는다() {
        // given
        givenTutoringData(null);
        givenLessons(TODAY, List.of(slot(LocalDate.of(2026, 12, 17), 18, SessionStatus.SCHEDULED)));
        given(teacherEventRepository.findSharedIn(TUTORING_ID, TODAY, TODAY.plusDays(SEARCH_DAYS))).willReturn(List.of(
                event(EventCategory.CONSULT, LocalDate.of(2026, 12, 16)),
                event(EventCategory.EXAM, LocalDate.of(2026, 12, 17))));

        // when
        ParentTutoringResponse response = parentTutoringService.get(TOKEN);

        // then — 메모는 응답에 담기지 않는다 (종류 · 날짜만)
        assertThat(response.upcoming()).containsExactly(
                ParentTutoringResponse.Upcoming.sharedEvent(LocalDate.of(2026, 12, 16), EventCategory.CONSULT),
                new ParentTutoringResponse.Upcoming(UpcomingType.FIRST_LESSON, LocalDate.of(2026, 12, 17),
                        LocalTime.of(18, 0)),
                ParentTutoringResponse.Upcoming.sharedEvent(LocalDate.of(2026, 12, 17), EventCategory.EXAM));
        assertThat(response.upcoming().get(0).startTime()).isNull();
        assertThat(response.upcoming().get(1).category()).isNull();
    }

    @Test
    @DisplayName("다가오는 수업이 없어도 공유 일정은 보인다")
    void 수업이_없어도_공유_일정은_보인다() {
        // given
        givenTutoringData(null);
        givenLessons(TODAY, List.of());
        given(teacherEventRepository.findSharedIn(TUTORING_ID, TODAY, TODAY.plusDays(SEARCH_DAYS)))
                .willReturn(List.of(event(EventCategory.EXAM, LocalDate.of(2027, 1, 5))));

        // when
        ParentTutoringResponse response = parentTutoringService.get(TOKEN);

        // then
        assertThat(response.upcoming()).containsExactly(
                ParentTutoringResponse.Upcoming.sharedEvent(LocalDate.of(2027, 1, 5), EventCategory.EXAM));
    }

    @Test
    @DisplayName("종료한 과외는 공유 일정도 찾지 않는다")
    void 종료_과외는_공유_일정도_없다() {
        // given
        tutoring.end(NOW.minusDays(3));
        givenTutoringData(null);

        // when
        ParentTutoringResponse response = parentTutoringService.get(TOKEN);

        // then
        assertThat(response.upcoming()).isEmpty();
        then(teacherEventRepository).should(never()).findSharedIn(any(), any(), any());
    }

    @ParameterizedTest(name = "학년 {0} · 학생 {1} · 번호 {2} → 표시 {3}")
    @CsvSource(nullValues = "null", value = {
            "8, true, 01000000003, true",
            "9, true, 01000000003, false",
            "0, true, 01000000003, false",
            "8, true, null, false",
            "8, false, null, false",
    })
    @DisplayName("숙제 알림 동의 칸은 현재 학년 초1~중2이고 번호 있는 학생이 있을 때만 보인다")
    void 숙제_동의_칸_표시_조건(int gradeLevel, boolean hasStudent, String phone, boolean visible) {
        // given
        tutoring = tutoring(gradeLevel, TODAY);
        parent = withId(Participant.createParent(tutoring, ParticipantLabel.MOTHER, "01000000002"), 31L);
        givenTutoringData(hasStudent ? Participant.createStudent(tutoring, phone) : null);
        givenLessons(TODAY, List.of());

        // when
        ParentTutoringResponse response = parentTutoringService.get(TOKEN);

        // then
        assertThat(response.homeworkConsent()).isEqualTo(new ParentTutoringResponse.HomeworkConsent(visible, false));
    }

    @Test
    @DisplayName("학부모가 이미 숙제 알림에 동의했으면 agreed가 true다")
    void 숙제_동의_상태() {
        // given
        tutoring = tutoring(7, TODAY);
        parent = withId(Participant.createParent(tutoring, ParticipantLabel.MOTHER, "01000000002"), 31L);
        Participant student = Participant.createStudent(tutoring, "01000000003");
        ReflectionTestUtils.setField(student, "guardianConsentAt", NOW.minusDays(1));
        givenTutoringData(student);
        givenLessons(TODAY, List.of());

        // when
        ParentTutoringResponse response = parentTutoringService.get(TOKEN);

        // then
        assertThat(response.homeworkConsent()).isEqualTo(new ParentTutoringResponse.HomeworkConsent(true, true));
    }

    @Test
    @DisplayName("링크가 올바르지 않으면 PARTICIPANT404_1이 그대로 나가고 초대 수락은 하지 않는다")
    void 링크가_없으면_PARTICIPANT404_1() {
        // given
        given(participantLinkService.resolveParent(TOKEN))
                .willThrow(new ParticipantException(ParticipantErrorCode.LINK_NOT_FOUND));

        // when & then
        assertThatThrownBy(() -> parentTutoringService.get(TOKEN))
                .isInstanceOf(ParticipantException.class)
                .extracting(e -> ((ProjectException) e).getErrorCode().getCode())
                .isEqualTo("PARTICIPANT404_1");
        then(participantLinkService).should(never()).acceptInvite(any());
    }

    // ===== 픽스처 =====

    private void givenTutoringData(Participant student) {
        given(participantLinkService.resolveParent(TOKEN)).willReturn(parent);
        given(participantRepository.findByTutoringIdAndRoleAndRemovedAtIsNull(TUTORING_ID, ParticipantRole.STUDENT))
                .willReturn(Optional.ofNullable(student));
        // 목요일 일정을 먼저 넣어도 요일 순으로 나온다.
        given(tutoringScheduleRepository.findEffectiveIn(List.of(TUTORING_ID), TODAY, TODAY)).willReturn(List.of(
                schedule(4, 18), schedule(1, 18)));
        Textbook ended = textbook("지난 교재");
        ReflectionTestUtils.setField(ended, "endedAt", NOW.minusDays(10));
        given(textbookRepository.findAllByTutoringIdOrderById(TUTORING_ID))
                .willReturn(List.of(textbook("수능특강"), ended));
        given(tutoringPolicyRepository.findAllByTutoringId(TUTORING_ID)).willReturn(List.of(policy()));
        CycleTimeline timeline = mock(CycleTimeline.class);
        given(timeline.currentCycleNo()).willReturn(1);
        given(lessonCalendar.timelines(List.of(tutoring))).willReturn(Map.of(TUTORING_ID, timeline));
    }

    private void givenLessons(LocalDate from, List<LessonSlot> slots) {
        given(lessonCalendar.lessonsOf(List.of(tutoring), from, from.plusDays(SEARCH_DAYS))).willReturn(slots);
    }

    private Tutoring tutoring(int gradeLevel, LocalDate createdDate) {
        TeacherProfile teacher = withId(TeacherProfile.create(
                User.createTeacher(Provider.KAKAO, "kakao-1", "teacher@sudam.app"), "한서윤",
                List.of(Subject.ENGLISH), null), 1L);
        Tutoring created = withId(Tutoring.builder().teacher(teacher).subjects(List.of(Subject.ENGLISH))
                .studentName("윤서아").gradeLevel(gradeLevel).gradeOther(gradeLevel == 0 ? "성인" : null)
                .gradeSchoolYear(2026).build(), TUTORING_ID);
        ReflectionTestUtils.setField(created, "createdAt", createdDate.atTime(9, 0));
        return created;
    }

    private TutoringSchedule schedule(int dayOfWeek, int startHour) {
        return TutoringSchedule.builder().tutoring(tutoring).dayOfWeek(dayOfWeek)
                .startTime(LocalTime.of(startHour, 0)).endTime(LocalTime.of(startHour + 2, 0))
                .effectiveFrom(TODAY.minusDays(30)).build();
    }

    private Textbook textbook(String name) {
        return Textbook.builder().tutoring(tutoring).name(name).progressUnit(ProgressUnit.PAGE).build();
    }

    private TutoringPolicy policy() {
        return withId(TutoringPolicy.builder().tutoring(tutoring).effectiveCycleNo(1).settlementSessionCnt(8)
                .paymentTiming(PaymentTiming.PREPAID).tuitionFee(360_000).bankCode("004").bankName("국민은행")
                .accountNumber("123-456-781492").accountHolder("한서윤").build(), 5L);
    }

    private TeacherEvent event(EventCategory category, LocalDate date) {
        return TeacherEvent.create(tutoring.getTeacher(), tutoring, category, date, "비공개 메모", true);
    }

    private LessonSlot slot(LocalDate date, int startHour, SessionStatus status) {
        return new LessonSlot(TUTORING_ID, null, 7L, date, date, LocalTime.of(startHour, 0),
                LocalTime.of(startHour + 2, 0), SessionType.REGULAR, status, null, null, false);
    }

    private static <T> T withId(T entity, Long id) {
        ReflectionTestUtils.setField(entity, "id", id);
        return entity;
    }
}
