package com.sudam.domain.record.service;

import com.sudam.domain.cycle.enums.CycleStatus;
import com.sudam.domain.record.exception.RecordException;
import com.sudam.domain.session.enums.SessionStatus;
import com.sudam.domain.session.enums.SessionType;
import com.sudam.domain.session.repository.SessionRepository;
import com.sudam.domain.session.repository.TutoringLastSettledDate;
import com.sudam.domain.session.service.LessonCalendar;
import com.sudam.domain.session.service.LessonRef;
import com.sudam.domain.session.service.LessonSlot;
import com.sudam.domain.tutoring.entity.Tutoring;
import com.sudam.domain.tutoring.entity.TutoringSchedule;
import com.sudam.domain.tutoring.repository.TutoringScheduleRepository;
import com.sudam.domain.user.enums.Subject;
import com.sudam.global.exception.ProjectException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;

@ExtendWith(MockitoExtension.class)
@DisplayName("RecordLessonFinder 기록할 회차 찾기")
class RecordLessonFinderTest {

    private static final LocalDate WEDNESDAY = LocalDate.of(2026, 9, 30);
    private static final Long TUTORING_ID = 10L;
    private static final Long SCHEDULE_ID = 31L;
    private static final Long SESSION_ID = 1201L;

    @Mock private TutoringScheduleRepository tutoringScheduleRepository;
    @Mock private LessonCalendar lessonCalendar;
    @Mock private SessionRepository sessionRepository;

    private RecordLessonFinder recordLessonFinder;
    private Tutoring tutoring;
    private TutoringSchedule schedule;

    @BeforeEach
    void setUp() {
        recordLessonFinder = new RecordLessonFinder(tutoringScheduleRepository, lessonCalendar, sessionRepository);
        tutoring = withId(tutoringOf(), TUTORING_ID);
        schedule = withId(scheduleOf(tutoring), SCHEDULE_ID);
    }

    @Test
    @DisplayName("저장 전 정규 회차를 (scheduleId, originalDate)로 찾는다")
    void 정규_회차_찾기() {
        // given
        LessonRef ref = LessonRef.ofSchedule(SCHEDULE_ID, WEDNESDAY);
        LessonSlot planned = planned(WEDNESDAY);
        given(tutoringScheduleRepository.findById(SCHEDULE_ID)).willReturn(Optional.of(schedule));
        given(lessonCalendar.findLesson(tutoring, ref)).willReturn(Optional.of(planned));
        givenLastSettledDate(null);

        // when
        LessonSlot lesson = recordLessonFinder.find(tutoring, ref);

        // then
        assertThat(lesson).isEqualTo(planned);
    }

    @Test
    @DisplayName("저장된 예정 회차(보강)를 sessionId로 찾는다. 일정은 조회하지 않는다")
    void 저장_회차_찾기() {
        // given
        LessonRef ref = LessonRef.ofSession(SESSION_ID);
        LessonSlot makeup = makeup(WEDNESDAY, SessionStatus.SCHEDULED);
        given(lessonCalendar.findLesson(tutoring, ref)).willReturn(Optional.of(makeup));
        // 정산된 날짜의 다음 날이면 기록할 수 있다.
        givenLastSettledDate(WEDNESDAY.minusDays(1));

        // when
        LessonSlot lesson = recordLessonFinder.find(tutoring, ref);

        // then
        assertThat(lesson).isEqualTo(makeup);
        then(tutoringScheduleRepository).shouldHaveNoInteractions();
    }

    @ParameterizedTest(name = "{0}")
    @CsvSource({"없는 일정", "다른 과외의 일정"})
    @DisplayName("scheduleId 경로에서 일정이 없거나 다른 과외의 일정이면 RECORD404_2")
    void 일정_없음(String situation) {
        // given
        Optional<TutoringSchedule> found = situation.equals("없는 일정")
                ? Optional.empty()
                : Optional.of(scheduleOf(withId(tutoringOf(), 99L)));
        given(tutoringScheduleRepository.findById(SCHEDULE_ID)).willReturn(found);

        // when & then
        assertRecordError(LessonRef.ofSchedule(SCHEDULE_ID, WEDNESDAY), "RECORD404_2");
        then(lessonCalendar).shouldHaveNoInteractions();
    }

    @Test
    @DisplayName("scheduleId 경로에서 일정의 수업 날짜가 아니면 RECORD400_1")
    void 수업_날짜_아님() {
        // given
        LessonRef ref = LessonRef.ofSchedule(SCHEDULE_ID, WEDNESDAY);
        given(tutoringScheduleRepository.findById(SCHEDULE_ID)).willReturn(Optional.of(schedule));
        given(lessonCalendar.findLesson(tutoring, ref)).willReturn(Optional.empty());

        // when & then
        assertRecordError(ref, "RECORD400_1");
    }

    @Test
    @DisplayName("sessionId 경로에서 회차가 없거나 다른 과외의 회차면 RECORD404_4")
    void 회차_없음() {
        // given
        LessonRef ref = LessonRef.ofSession(SESSION_ID);
        given(lessonCalendar.findLesson(tutoring, ref)).willReturn(Optional.empty());

        // when & then
        assertRecordError(ref, "RECORD404_4");
    }

    @ParameterizedTest(name = "{0} → {1}")
    @CsvSource({"COMPLETED, RECORD409_1", "CANCELED, RECORD409_3"})
    @DisplayName("이미 기록한 회차면 RECORD409_1, 휴강한 회차면 RECORD409_3")
    void 기록할_수_없는_상태(SessionStatus status, String code) {
        // given
        LessonRef ref = LessonRef.ofSession(SESSION_ID);
        given(lessonCalendar.findLesson(tutoring, ref)).willReturn(Optional.of(makeup(WEDNESDAY, status)));

        // when & then
        assertRecordError(ref, code);
    }

    @Test
    @DisplayName("scheduleId로 왔는데 그 날짜에 저장된 예정 회차(시간 변경)가 있으면 RECORD409_5")
    void 시간_변경_회차를_일정으로_요청() {
        // given
        LessonRef ref = LessonRef.ofSchedule(SCHEDULE_ID, WEDNESDAY);
        LessonSlot timeChanged = new LessonSlot(TUTORING_ID, SESSION_ID, SCHEDULE_ID, WEDNESDAY, WEDNESDAY,
                LocalTime.of(20, 0), LocalTime.of(21, 30), SessionType.REGULAR, SessionStatus.SCHEDULED,
                null, null, true);
        given(tutoringScheduleRepository.findById(SCHEDULE_ID)).willReturn(Optional.of(schedule));
        given(lessonCalendar.findLesson(tutoring, ref)).willReturn(Optional.of(timeChanged));

        // when & then
        assertRecordError(ref, "RECORD409_5");
    }

    @Test
    @DisplayName("마지막 정산 날짜까지의 회차면 RECORD409_4")
    void 정산된_날짜() {
        // given
        LessonRef ref = LessonRef.ofSession(SESSION_ID);
        given(lessonCalendar.findLesson(tutoring, ref)).willReturn(Optional.of(makeup(WEDNESDAY, SessionStatus.SCHEDULED)));
        givenLastSettledDate(WEDNESDAY);

        // when & then
        assertRecordError(ref, "RECORD409_4");
    }

    @Test
    @DisplayName("기록 화면은 sessionId로 연 기록한 회차를 정산 여부와 상관없이 수정 모드로 돌려준다")
    void 기록_화면_기록한_회차() {
        // given
        LessonRef ref = LessonRef.ofSession(SESSION_ID);
        LessonSlot recorded = makeup(WEDNESDAY, SessionStatus.COMPLETED);
        given(lessonCalendar.findLesson(tutoring, ref)).willReturn(Optional.of(recorded));

        // when
        LessonSlot lesson = recordLessonFinder.findForForm(tutoring, ref);

        // then
        assertThat(lesson).isEqualTo(recorded);
        // 정산된 날짜여도 수정 모드로 열어야 하므로 정산 검사를 하지 않는다.
        then(sessionRepository).shouldHaveNoInteractions();
    }

    @Test
    @DisplayName("기록 화면도 휴강한 회차면 find와 같이 RECORD409_3")
    void 기록_화면_휴강_회차() {
        // given
        LessonRef ref = LessonRef.ofSession(SESSION_ID);
        given(lessonCalendar.findLesson(tutoring, ref)).willReturn(Optional.of(makeup(WEDNESDAY, SessionStatus.CANCELED)));

        // when & then
        assertThatThrownBy(() -> recordLessonFinder.findForForm(tutoring, ref))
                .isInstanceOf(RecordException.class)
                .extracting(e -> ((ProjectException) e).getErrorCode().getCode())
                .isEqualTo("RECORD409_3");
    }

    @Test
    @DisplayName("종료한 과외도 기록 화면은 sessionId로 연 기록한 회차를 보기로 돌려준다")
    void 기록_화면_종료_과외_기록한_회차() {
        // given
        tutoring.end(LocalDateTime.of(2026, 10, 1, 12, 0));
        LessonSlot recorded = makeup(WEDNESDAY, SessionStatus.COMPLETED);
        given(lessonCalendar.findRecordedLesson(tutoring, SESSION_ID)).willReturn(Optional.of(recorded));

        // when
        LessonSlot lesson = recordLessonFinder.findForForm(tutoring, LessonRef.ofSession(SESSION_ID));

        // then
        assertThat(lesson).isEqualTo(recorded);
    }

    @Test
    @DisplayName("종료한 과외에서 기록 안 한 회차를 sessionId로 열면 RECORD404_4")
    void 기록_화면_종료_과외_미기록_회차() {
        // given
        tutoring.end(LocalDateTime.of(2026, 10, 1, 12, 0));
        given(lessonCalendar.findRecordedLesson(tutoring, SESSION_ID)).willReturn(Optional.empty());

        // when & then
        assertThatThrownBy(() -> recordLessonFinder.findForForm(tutoring, LessonRef.ofSession(SESSION_ID)))
                .isInstanceOf(RecordException.class)
                .extracting(e -> ((ProjectException) e).getErrorCode().getCode())
                .isEqualTo("RECORD404_4");
    }

    @Test
    @DisplayName("[그 수업으로] 정규 회차를 예정일 3일 뒤로 옮기면 통과하고, 기록 날짜의 정산 여부도 확인한다")
    void 그_수업으로_3일_안() {
        // given
        givenLastSettledDate(null);

        // when & then: 예외 없이 끝난다
        recordLessonFinder.checkMovable(tutoring, planned(WEDNESDAY), WEDNESDAY.plusDays(3));
        then(sessionRepository).should().findLastSettledDates(List.of(TUTORING_ID), CycleStatus.SETTLED);
    }

    @ParameterizedTest(name = "{0}")
    @CsvSource({"예정일과 4일 차이", "보강 회차"})
    @DisplayName("[그 수업으로] 예정일과 3일 넘게 차이 나거나 보강 회차면 RECORD400_4")
    void 그_수업으로_옮길_수_없음(String situation) {
        // given
        LessonSlot lesson = situation.equals("보강 회차")
                ? makeup(WEDNESDAY, SessionStatus.SCHEDULED)
                : planned(WEDNESDAY);
        LocalDate recordDate = situation.equals("보강 회차") ? WEDNESDAY.minusDays(1) : WEDNESDAY.minusDays(4);

        // when & then
        assertThatThrownBy(() -> recordLessonFinder.checkMovable(tutoring, lesson, recordDate))
                .isInstanceOf(RecordException.class)
                .extracting(e -> ((ProjectException) e).getErrorCode().getCode())
                .isEqualTo("RECORD400_4");
    }

    @Test
    @DisplayName("[그 수업으로] 앞당긴 기록 날짜가 정산된 날짜면 RECORD409_4")
    void 그_수업으로_정산된_날짜() {
        // given: 예정일(수)은 정산 뒤지만 기록 날짜(월)는 정산 날짜다
        givenLastSettledDate(WEDNESDAY.minusDays(2));

        // when & then
        assertThatThrownBy(() -> recordLessonFinder.checkMovable(tutoring, planned(WEDNESDAY), WEDNESDAY.minusDays(2)))
                .isInstanceOf(RecordException.class)
                .extracting(e -> ((ProjectException) e).getErrorCode().getCode())
                .isEqualTo("RECORD409_4");
    }

    @Test
    @DisplayName("과외를 만든 날보다 앞 날짜면 RECORD400_5, 만든 날부터는 통과한다")
    void 과외_시작_전_날짜() {
        // given
        ReflectionTestUtils.setField(tutoring, "createdAt", WEDNESDAY.atTime(10, 0));

        // when & then
        assertThatThrownBy(() -> recordLessonFinder.checkNotBeforeStart(tutoring, WEDNESDAY.minusDays(1)))
                .isInstanceOf(RecordException.class)
                .extracting(e -> ((ProjectException) e).getErrorCode().getCode())
                .isEqualTo("RECORD400_5");
        recordLessonFinder.checkNotBeforeStart(tutoring, WEDNESDAY);
    }

    // 정산한 사이클이 없으면(null) 집계 쿼리 결과가 비어 있다.
    private void givenLastSettledDate(LocalDate lastSettledDate) {
        List<TutoringLastSettledDate> rows = lastSettledDate == null
                ? List.of()
                : List.of(new TutoringLastSettledDate(TUTORING_ID, lastSettledDate));
        given(sessionRepository.findLastSettledDates(List.of(TUTORING_ID), CycleStatus.SETTLED)).willReturn(rows);
    }

    private void assertRecordError(LessonRef ref, String code) {
        assertThatThrownBy(() -> recordLessonFinder.find(tutoring, ref))
                .isInstanceOf(RecordException.class)
                .extracting(e -> ((ProjectException) e).getErrorCode().getCode())
                .isEqualTo(code);
    }

    // 계산된 예정 회차 (저장 전 정규 회차).
    private static LessonSlot planned(LocalDate date) {
        return new LessonSlot(TUTORING_ID, null, SCHEDULE_ID, date, date, LocalTime.of(18, 0),
                LocalTime.of(19, 30), SessionType.REGULAR, SessionStatus.SCHEDULED, null, null, false);
    }

    // 저장된 보강 회차. 일정 · 원래 날짜가 없다.
    private static LessonSlot makeup(LocalDate date, SessionStatus status) {
        return new LessonSlot(TUTORING_ID, SESSION_ID, null, null, date, LocalTime.of(16, 0),
                LocalTime.of(17, 30), SessionType.MAKEUP, status, null, null, false);
    }

    private static Tutoring tutoringOf() {
        return Tutoring.builder().subjects(List.of(Subject.ENGLISH))
                .studentName("윤서아").gradeLevel(9).gradeSchoolYear(2026).build();
    }

    private static TutoringSchedule scheduleOf(Tutoring tutoring) {
        return TutoringSchedule.builder().tutoring(tutoring).dayOfWeek(3)
                .startTime(LocalTime.of(18, 0)).endTime(LocalTime.of(19, 30))
                .effectiveFrom(LocalDate.of(2026, 9, 1)).build();
    }

    private static <T> T withId(T entity, Long id) {
        ReflectionTestUtils.setField(entity, "id", id);
        return entity;
    }
}
