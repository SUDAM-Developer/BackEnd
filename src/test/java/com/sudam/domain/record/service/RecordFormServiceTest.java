package com.sudam.domain.record.service;

import com.sudam.domain.cycle.entity.Cycle;
import com.sudam.domain.cycle.enums.CycleStatus;
import com.sudam.domain.cycle.repository.CycleRepository;
import com.sudam.domain.record.dto.response.RecordFormResponse;
import com.sudam.domain.record.dto.response.RecordFormResponse.TextbookItem;
import com.sudam.domain.record.entity.SessionProgress;
import com.sudam.domain.record.entity.SessionRecord;
import com.sudam.domain.record.enums.HomeworkResult;
import com.sudam.domain.record.enums.Understanding;
import com.sudam.domain.record.exception.RecordException;
import com.sudam.domain.record.exception.code.RecordErrorCode;
import com.sudam.domain.record.repository.SessionProgressRepository;
import com.sudam.domain.record.repository.SessionRecordRepository;
import com.sudam.domain.record.repository.TextbookLastPosition;
import com.sudam.domain.session.entity.Session;
import com.sudam.domain.session.enums.SessionStatus;
import com.sudam.domain.session.enums.SessionType;
import com.sudam.domain.session.service.CycleTimeline;
import com.sudam.domain.session.repository.SessionRepository;
import com.sudam.domain.session.service.LessonCalendar;
import com.sudam.domain.session.service.LessonRef;
import com.sudam.domain.session.service.LessonSlot;
import com.sudam.domain.session.service.SlotCycle;
import com.sudam.domain.tutoring.entity.Textbook;
import com.sudam.domain.tutoring.entity.Tutoring;
import com.sudam.domain.tutoring.entity.TutoringPolicy;
import com.sudam.domain.tutoring.enums.ProgressUnit;
import com.sudam.domain.tutoring.repository.TextbookRepository;
import com.sudam.domain.tutoring.repository.TutoringPolicyRepository;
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
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;

@ExtendWith(MockitoExtension.class)
@DisplayName("RecordFormService 회차 기록 화면 조회")
class RecordFormServiceTest {

    private static final LocalDate WEDNESDAY = LocalDate.of(2026, 9, 30);
    private static final Long TEACHER_ID = 1L;
    private static final Long TUTORING_ID = 10L;
    private static final Long SCHEDULE_ID = 31L;
    private static final Long SESSION_ID = 1201L;

    @Mock private TutoringRepository tutoringRepository;
    @Mock private RecordLessonFinder recordLessonFinder;
    @Mock private LessonCalendar lessonCalendar;
    @Mock private CycleRepository cycleRepository;
    @Mock private TutoringPolicyRepository tutoringPolicyRepository;
    @Mock private TextbookRepository textbookRepository;
    @Mock private SessionProgressRepository sessionProgressRepository;
    @Mock private SessionRecordRepository sessionRecordRepository;
    @Mock private SessionRepository sessionRepository;

    private RecordFormService recordFormService;
    private Tutoring tutoring;

    @BeforeEach
    void setUp() {
        recordFormService = new RecordFormService(tutoringRepository, recordLessonFinder, lessonCalendar,
                cycleRepository, tutoringPolicyRepository, textbookRepository, sessionProgressRepository,
                sessionRecordRepository, sessionRepository);

        TeacherProfile teacher = withId(TeacherProfile.create(
                User.createTeacher(Provider.KAKAO, "kakao-1", "teacher@sudam.app"),
                "한서윤", List.of(Subject.ENGLISH), null), TEACHER_ID);
        tutoring = withId(tutoringOf(teacher), TUTORING_ID);
    }

    @Test
    @DisplayName("저장 전 회차면 회차 · 사이클 · 교재 · 지난 숙제를 각 필드에 담고 sessionId · record는 null이다")
    void 기록_화면_조회_성공() {
        // given
        givenOpenableLesson(WEDNESDAY);
        given(sessionProgressRepository.findPositionsBefore(TUTORING_ID, WEDNESDAY)).willReturn(List.of());
        given(textbookRepository.findAllByTutoringIdOrderById(TUTORING_ID)).willReturn(List.of());
        given(sessionRecordRepository.findPreviousHomework(TUTORING_ID, WEDNESDAY)).willReturn(Optional.of("6강 예습"));

        // when
        RecordFormResponse response = recordFormService.getRecordForm(TEACHER_ID, TUTORING_ID, regularRef(WEDNESDAY));

        // then
        // 빌더로 만든 응답이라 필드가 빠지거나 뒤바뀌어도 컴파일되므로, 모든 필드를 서로 다른 값으로 확인한다.
        assertThat(response.sessionId()).isNull();
        assertThat(response.scheduleId()).isEqualTo(SCHEDULE_ID);
        assertThat(response.originalDate()).isEqualTo(WEDNESDAY);
        assertThat(response.sessionDate()).isEqualTo(WEDNESDAY);
        assertThat(response.startTime()).isEqualTo(LocalTime.of(18, 0));
        assertThat(response.endTime()).isEqualTo(LocalTime.of(19, 30));
        assertThat(response.sessionType()).isEqualTo(SessionType.REGULAR);
        assertThat(response.studentName()).isEqualTo("윤서아");
        assertThat(response.sameDayCancelRecognized()).isTrue();
        assertThat(response.noInCycle()).isEqualTo(8);
        assertThat(response.cycle()).isEqualTo(new RecordFormResponse.CycleSummary(2, 7, 9));
        assertThat(response.textbooks()).isEmpty();
        assertThat(response.previousHomework()).isEqualTo("6강 예습");
        assertThat(response.record()).isNull();
    }

    @Test
    @DisplayName("교재마다 최근 회차의 끝 진도를 쓰고, 앞선 기록이 없는 교재는 교재의 시작 진도를 쓴다")
    void 교재별_지난_진도() {
        // given
        givenOpenableLesson(WEDNESDAY);
        Textbook english = withId(textbookOf("수능특강 영어", ProgressUnit.CUSTOM, "강", 0), 11L);
        Textbook grammar = withId(textbookOf("Grammar Zone 기본", ProgressUnit.UNIT, null, 0), 12L);
        Textbook fresh = withId(textbookOf("새 교재", ProgressUnit.UNIT, null, 3), 13L);
        // 쿼리는 최근 회차부터 온다: 교재 11은 7(최근)과 5(이전)가 있으니 7이어야 한다.
        given(sessionProgressRepository.findPositionsBefore(TUTORING_ID, WEDNESDAY)).willReturn(List.of(
                new TextbookLastPosition(11L, 7),
                new TextbookLastPosition(12L, 17),
                new TextbookLastPosition(11L, 5)));
        given(textbookRepository.findAllByTutoringIdOrderById(TUTORING_ID)).willReturn(List.of(english, grammar, fresh));
        given(sessionRecordRepository.findPreviousHomework(TUTORING_ID, WEDNESDAY)).willReturn(Optional.empty());

        // when
        RecordFormResponse response = recordFormService.getRecordForm(TEACHER_ID, TUTORING_ID, regularRef(WEDNESDAY));

        // then
        assertThat(response.textbooks()).containsExactly(
                new TextbookItem(11L, "수능특강 영어", ProgressUnit.CUSTOM, "강", 7),
                new TextbookItem(12L, "Grammar Zone 기본", ProgressUnit.UNIT, null, 17),
                new TextbookItem(13L, "새 교재", ProgressUnit.UNIT, null, 3));
        assertThat(response.previousHomework()).isNull();
    }

    @Test
    @DisplayName("사이클 타임라인의 예측 범위(until)는 기록할 회차의 날짜다")
    void 타임라인_예측_범위() {
        // given
        givenOpenableLesson(WEDNESDAY);

        // when
        recordFormService.getRecordForm(TEACHER_ID, TUTORING_ID, regularRef(WEDNESDAY));

        // then
        // 오늘 이후 날짜면 그 날짜까지 예측하고, 지난 날짜면 타임라인이 예정 회차를 펼치지 않는다 (LessonCalendar.timelines).
        then(lessonCalendar).should().timelines(List.of(tutoring), WEDNESDAY);
    }

    @ParameterizedTest(name = "{0}")
    @CsvSource({"없는 과외", "삭제된 과외", "다른 선생님의 과외"})
    @DisplayName("과외가 없거나 삭제됐거나 다른 선생님의 과외면 RECORD404_1")
    void 과외_없음(String situation) {
        // given
        switch (situation) {
            case "없는 과외" -> given(tutoringRepository.findById(TUTORING_ID)).willReturn(Optional.empty());
            case "삭제된 과외" -> {
                tutoring.delete(LocalDateTime.of(2026, 10, 1, 0, 0));
                given(tutoringRepository.findById(TUTORING_ID)).willReturn(Optional.of(tutoring));
            }
            default -> given(tutoringRepository.findById(TUTORING_ID)).willReturn(Optional.of(tutoring));
        }
        Long teacherId = situation.equals("다른 선생님의 과외") ? 2L : TEACHER_ID;

        // when & then
        assertRecordError(teacherId, WEDNESDAY, "RECORD404_1");
    }

    @Test
    @DisplayName("보강 회차를 sessionId로 열면 그 행의 날짜 · 시각을 담고, 지난 진도 · 숙제는 그 날짜 기준이다")
    void 보강_회차_조회() {
        // given
        LessonRef ref = LessonRef.ofSession(SESSION_ID);
        LessonSlot makeup = new LessonSlot(TUTORING_ID, SESSION_ID, null, null, WEDNESDAY, LocalTime.of(16, 0),
                LocalTime.of(17, 30), SessionType.MAKEUP, SessionStatus.SCHEDULED, null, null, false);
        givenOpenableLesson(ref, makeup);
        given(sessionProgressRepository.findPositionsBefore(TUTORING_ID, WEDNESDAY)).willReturn(List.of());
        given(textbookRepository.findAllByTutoringIdOrderById(TUTORING_ID)).willReturn(List.of());
        given(sessionRecordRepository.findPreviousHomework(TUTORING_ID, WEDNESDAY)).willReturn(Optional.of("6강 예습"));

        // when
        RecordFormResponse response = recordFormService.getRecordForm(TEACHER_ID, TUTORING_ID, ref);

        // then
        assertThat(response.sessionId()).isEqualTo(SESSION_ID);
        assertThat(response.scheduleId()).isNull();
        assertThat(response.originalDate()).isNull();
        assertThat(response.sessionDate()).isEqualTo(WEDNESDAY);
        assertThat(response.startTime()).isEqualTo(LocalTime.of(16, 0));
        assertThat(response.sessionType()).isEqualTo(SessionType.MAKEUP);
        assertThat(response.noInCycle()).isEqualTo(8);
        assertThat(response.previousHomework()).isEqualTo("6강 예습");
    }

    @Test
    @DisplayName("기록한 회차를 sessionId로 열면 record에 저장된 기록 · 진도를 담는다")
    void 기록한_회차_수정_모드() {
        // given
        LessonRef ref = LessonRef.ofSession(SESSION_ID);
        LessonSlot recorded = new LessonSlot(TUTORING_ID, SESSION_ID, SCHEDULE_ID, WEDNESDAY, WEDNESDAY,
                LocalTime.of(18, 0), LocalTime.of(19, 30), SessionType.REGULAR, SessionStatus.COMPLETED,
                null, null, false);
        givenOpenableLesson(ref, recorded);
        given(sessionProgressRepository.findPositionsBefore(TUTORING_ID, WEDNESDAY)).willReturn(List.of());
        given(textbookRepository.findAllByTutoringIdOrderById(TUTORING_ID)).willReturn(List.of());
        given(sessionRecordRepository.findPreviousHomework(TUTORING_ID, WEDNESDAY)).willReturn(Optional.empty());
        given(sessionRecordRepository.findBySessionId(SESSION_ID)).willReturn(Optional.of(SessionRecord.create(
                null, Understanding.MEDIUM, HomeworkResult.PARTIAL, "8강 풀기", "집중이 좋았음")));
        Textbook english = withId(textbookOf("수능특강 영어", ProgressUnit.CUSTOM, "강", 0), 11L);
        given(sessionProgressRepository.findAllBySessionIdOrderByTextbookId(SESSION_ID))
                .willReturn(List.of(SessionProgress.create(null, english, 6, 7)));

        // when
        RecordFormResponse response = recordFormService.getRecordForm(TEACHER_ID, TUTORING_ID, ref);

        // then
        assertThat(response.record()).isEqualTo(new RecordFormResponse.RecordDetail(Understanding.MEDIUM,
                HomeworkResult.PARTIAL, "8강 풀기", "집중이 좋았음",
                List.of(new RecordFormResponse.ProgressItem(11L, 6, 7))));
    }

    @Test
    @DisplayName("회차 검사(RecordLessonFinder)에서 막히면 그 코드를 그대로 돌려주고 사이클 순번을 계산하지 않는다")
    void 회차_검사_실패() {
        // given
        given(tutoringRepository.findById(TUTORING_ID)).willReturn(Optional.of(tutoring));
        given(recordLessonFinder.findForForm(tutoring, regularRef(WEDNESDAY)))
                .willThrow(new RecordException(RecordErrorCode.ALREADY_CANCELED));

        // when & then
        assertRecordError(TEACHER_ID, WEDNESDAY, "RECORD409_3");
        // 휴강 회차는 순번이 null이라, 응답을 만들기 전에 막혔는지 확인한다.
        then(lessonCalendar).should(never()).timelines(anyCollection(), any());
    }

    @Test
    @DisplayName("진행 중 사이클이 없으면 RECORD409_2")
    void 진행_중_사이클_없음() {
        // given
        given(tutoringRepository.findById(TUTORING_ID)).willReturn(Optional.of(tutoring));
        given(recordLessonFinder.findForForm(tutoring, regularRef(WEDNESDAY))).willReturn(planned(WEDNESDAY));
        CycleTimeline timeline = mock(CycleTimeline.class);
        given(lessonCalendar.timelines(any(), any())).willReturn(Map.of(TUTORING_ID, timeline));
        given(cycleRepository.findByTutoringIdAndStatus(TUTORING_ID, CycleStatus.IN_PROGRESS))
                .willReturn(Optional.empty());

        // when & then
        assertRecordError(TEACHER_ID, WEDNESDAY, "RECORD409_2");
    }

    @Test
    @DisplayName("종료한 과외의 기록한 회차는 진행 중 사이클 없이 열고, 휴강 시트 안내는 false다")
    void 종료_과외_기록_보기() {
        // given
        tutoring.end(LocalDateTime.of(2026, 10, 1, 12, 0));
        LessonRef ref = LessonRef.ofSession(SESSION_ID);
        LessonSlot recorded = new LessonSlot(TUTORING_ID, SESSION_ID, SCHEDULE_ID, WEDNESDAY, WEDNESDAY,
                LocalTime.of(18, 0), LocalTime.of(19, 30), SessionType.REGULAR, SessionStatus.COMPLETED,
                null, null, false);
        given(tutoringRepository.findById(TUTORING_ID)).willReturn(Optional.of(tutoring));
        given(recordLessonFinder.findForForm(tutoring, ref)).willReturn(recorded);
        CycleTimeline timeline = mock(CycleTimeline.class);
        given(timeline.cycleOf(recorded)).willReturn(new SlotCycle(2, 8, 7, 9, false, true));
        given(lessonCalendar.timelines(any(), any())).willReturn(Map.of(TUTORING_ID, timeline));
        given(sessionProgressRepository.findPositionsBefore(TUTORING_ID, WEDNESDAY)).willReturn(List.of());
        given(textbookRepository.findAllByTutoringIdOrderById(TUTORING_ID)).willReturn(List.of());
        given(sessionRecordRepository.findPreviousHomework(TUTORING_ID, WEDNESDAY)).willReturn(Optional.empty());
        given(sessionRecordRepository.findBySessionId(SESSION_ID)).willReturn(Optional.of(SessionRecord.create(
                null, Understanding.MEDIUM, HomeworkResult.PARTIAL, "8강 풀기", "집중이 좋았음")));
        given(sessionProgressRepository.findAllBySessionIdOrderByTextbookId(SESSION_ID)).willReturn(List.of());

        // when
        RecordFormResponse response = recordFormService.getRecordForm(TEACHER_ID, TUTORING_ID, ref);

        // then
        assertThat(response.sessionId()).isEqualTo(SESSION_ID);
        assertThat(response.sameDayCancelRecognized()).isFalse();
        then(cycleRepository).shouldHaveNoInteractions();
    }

    @Test
    @DisplayName("날짜로 열면 추가 회차 기준 화면에 그날 기록한 회차와 ±3일 안 가장 가까운 미기록 정규 회차를 담는다")
    void 날짜로_열기() {
        // given: 수요일을 골랐다. 월(-2) 정규 예정, 수 기록함, 목(+1) 보강 예정, 금(+2) 정규 예정
        givenOpenableDate(WEDNESDAY, List.of(
                planned(WEDNESDAY.minusDays(2)),
                new LessonSlot(TUTORING_ID, 900L, SCHEDULE_ID, WEDNESDAY, WEDNESDAY, LocalTime.of(18, 0),
                        LocalTime.of(19, 30), SessionType.REGULAR, SessionStatus.COMPLETED, null, null, false),
                new LessonSlot(TUTORING_ID, SESSION_ID, null, null, WEDNESDAY.plusDays(1), LocalTime.of(16, 0),
                        LocalTime.of(17, 30), SessionType.MAKEUP, SessionStatus.SCHEDULED, null, null, false),
                planned(WEDNESDAY.plusDays(2))));

        // when
        RecordFormResponse response = recordFormService.getRecordFormByDate(TEACHER_ID, TUTORING_ID, WEDNESDAY);

        // then
        assertThat(response.sessionId()).isNull();
        assertThat(response.scheduleId()).isNull();
        assertThat(response.originalDate()).isNull();
        assertThat(response.sessionDate()).isEqualTo(WEDNESDAY);
        assertThat(response.startTime()).isNull();
        assertThat(response.sessionType()).isEqualTo(SessionType.EXTRA);
        assertThat(response.sameDayCancelRecognized()).isTrue();
        // 진행 중 사이클 인정 3회 → 지금 기록하면 4번째
        assertThat(response.noInCycle()).isEqualTo(4);
        assertThat(response.cycle()).isEqualTo(new RecordFormResponse.CycleSummary(2, 3, 9));
        assertThat(response.previousHomework()).isEqualTo("6강 예습");
        assertThat(response.record()).isNull();
        assertThat(response.sameDayRecordSessionId()).isEqualTo(900L);
        // 보강(목)은 빼고, 월 · 금이 같은 거리(2일)라 앞 날짜인 월요일
        assertThat(response.nearbyLesson()).isEqualTo(new RecordFormResponse.NearbyLesson(
                null, SCHEDULE_ID, WEDNESDAY.minusDays(2), WEDNESDAY.minusDays(2)));
        then(lessonCalendar).should().lessonsOf(List.of(tutoring), WEDNESDAY.minusDays(3), WEDNESDAY.plusDays(3));
        then(recordLessonFinder).should().checkNotSettled(tutoring, WEDNESDAY);
    }

    @Test
    @DisplayName("날짜로 열었는데 ±3일 안에 수업이 없으면 sameDayRecordSessionId · nearbyLesson이 null이다")
    void 날짜로_열기_주변_수업_없음() {
        // given
        givenOpenableDate(WEDNESDAY, List.of());

        // when
        RecordFormResponse response = recordFormService.getRecordFormByDate(TEACHER_ID, TUTORING_ID, WEDNESDAY);

        // then
        assertThat(response.sameDayRecordSessionId()).isNull();
        assertThat(response.nearbyLesson()).isNull();
    }

    // 날짜로 열 때 과외 · 진행 중 사이클(인정 3회) · 정책(정산 9회) · 교재 · 숙제 · ±3일 회차를 준비한다.
    private void givenOpenableDate(LocalDate date, List<LessonSlot> lessons) {
        given(tutoringRepository.findById(TUTORING_ID)).willReturn(Optional.of(tutoring));
        Cycle cycle = withId(Cycle.open(tutoring, 2, LocalDateTime.of(2026, 9, 1, 0, 0)), 88L);
        given(cycleRepository.findByTutoringIdAndStatus(TUTORING_ID, CycleStatus.IN_PROGRESS))
                .willReturn(Optional.of(cycle));
        given(sessionRepository.findRecognizedInCycle(88L))
                .willReturn(List.of(mock(Session.class), mock(Session.class), mock(Session.class)));
        TutoringPolicy policy = mock(TutoringPolicy.class);
        given(policy.isSameDayCancelRecognized()).willReturn(true);
        given(policy.getSettlementSessionCnt()).willReturn(9);
        given(tutoringPolicyRepository.findAllByTutoringId(TUTORING_ID)).willReturn(List.of(policy));
        given(lessonCalendar.lessonsOf(List.of(tutoring), date.minusDays(3), date.plusDays(3))).willReturn(lessons);
        given(sessionProgressRepository.findPositionsBefore(TUTORING_ID, date)).willReturn(List.of());
        given(textbookRepository.findAllByTutoringIdOrderById(TUTORING_ID)).willReturn(List.of());
        given(sessionRecordRepository.findPreviousHomework(TUTORING_ID, date)).willReturn(Optional.of("6강 예습"));
    }

    // 과외 · 회차 · 진행 중 사이클 · 타임라인까지 통과하는 상태. 교재 · 숙제 조회는 테스트마다 정한다.
    private void givenOpenableLesson(LocalDate date) {
        givenOpenableLesson(regularRef(date), planned(date));
    }

    private void givenOpenableLesson(LessonRef ref, LessonSlot lesson) {
        given(tutoringRepository.findById(TUTORING_ID)).willReturn(Optional.of(tutoring));
        given(recordLessonFinder.findForForm(tutoring, ref)).willReturn(lesson);
        given(cycleRepository.findByTutoringIdAndStatus(TUTORING_ID, CycleStatus.IN_PROGRESS))
                .willReturn(Optional.of(Cycle.open(tutoring, 2, LocalDateTime.of(2026, 9, 1, 0, 0))));
        CycleTimeline timeline = mock(CycleTimeline.class);
        given(timeline.cycleOf(lesson)).willReturn(new SlotCycle(2, 8, 7, 9, false, true));
        given(lessonCalendar.timelines(any(), any())).willReturn(Map.of(TUTORING_ID, timeline));
        // 정책 생성은 P0에서 항상 미인정이라, 값이 응답까지 이어지는지 보려고 인정 정책을 mock으로 둔다.
        TutoringPolicy policy = mock(TutoringPolicy.class);
        given(policy.isSameDayCancelRecognized()).willReturn(true);
        given(tutoringPolicyRepository.findAllByTutoringId(TUTORING_ID)).willReturn(List.of(policy));
    }

    private void assertRecordError(Long teacherId, LocalDate date, String code) {
        assertThatThrownBy(() -> recordFormService.getRecordForm(teacherId, TUTORING_ID, regularRef(date)))
                .isInstanceOf(RecordException.class)
                .extracting(e -> ((ProjectException) e).getErrorCode().getCode())
                .isEqualTo(code);
    }

    private static LessonRef regularRef(LocalDate date) {
        return LessonRef.ofSchedule(SCHEDULE_ID, date);
    }

    // 계산된 예정 회차 (저장 전 정규 회차).
    private static LessonSlot planned(LocalDate date) {
        return new LessonSlot(TUTORING_ID, null, SCHEDULE_ID, date, date, LocalTime.of(18, 0),
                LocalTime.of(19, 30), SessionType.REGULAR, SessionStatus.SCHEDULED, null, null, false);
    }

    private static Tutoring tutoringOf(TeacherProfile teacher) {
        return Tutoring.builder().teacher(teacher).subjects(List.of(Subject.ENGLISH))
                .studentName("윤서아").gradeLevel(9).gradeSchoolYear(2026).build();
    }

    private Textbook textbookOf(String name, ProgressUnit unit, String customLabel, int startPosition) {
        return Textbook.builder().tutoring(tutoring).name(name).progressUnit(unit)
                .customUnitLabel(customLabel).startPosition(startPosition).build();
    }

    private static <T> T withId(T entity, Long id) {
        ReflectionTestUtils.setField(entity, "id", id);
        return entity;
    }
}
