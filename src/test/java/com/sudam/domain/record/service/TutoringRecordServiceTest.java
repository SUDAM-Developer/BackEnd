package com.sudam.domain.record.service;

import com.sudam.domain.settlement.dto.SettlementResult;
import com.sudam.domain.settlement.service.SettlementService;
import com.sudam.domain.cycle.entity.Cycle;
import com.sudam.domain.cycle.enums.CycleStatus;
import com.sudam.domain.cycle.repository.CycleRepository;
import com.sudam.domain.record.dto.request.SaveRecordRequest;
import com.sudam.domain.record.dto.request.SaveRecordRequest.ProgressRequest;
import com.sudam.domain.record.dto.request.UpdateRecordRequest;
import com.sudam.domain.record.dto.response.SaveRecordResponse;
import com.sudam.domain.record.dto.response.UpdateRecordResponse;
import com.sudam.domain.record.entity.SessionRecord;
import com.sudam.domain.record.enums.HomeworkResult;
import com.sudam.domain.record.enums.Understanding;
import com.sudam.domain.record.exception.RecordException;
import com.sudam.domain.record.exception.code.RecordErrorCode;
import com.sudam.domain.record.repository.SessionProgressRepository;
import com.sudam.domain.record.repository.SessionRecordRepository;
import com.sudam.domain.report.entity.SettlementReport;
import com.sudam.domain.report.repository.SettlementReportRepository;
import com.sudam.domain.report.service.SettlementReportGenerator;
import com.sudam.domain.session.entity.Session;
import com.sudam.domain.session.enums.SessionStatus;
import com.sudam.domain.session.enums.SessionType;
import com.sudam.domain.session.repository.SessionRepository;
import com.sudam.domain.session.service.LessonRef;
import com.sudam.domain.session.service.LessonSlot;
import com.sudam.domain.tutoring.entity.Textbook;
import com.sudam.domain.tutoring.entity.Tutoring;
import com.sudam.domain.tutoring.entity.TutoringPolicy;
import com.sudam.domain.tutoring.entity.TutoringSchedule;
import com.sudam.domain.tutoring.enums.ProgressUnit;
import com.sudam.domain.tutoring.repository.TextbookRepository;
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
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
@DisplayName("TutoringRecordService 수업 기록 저장")
class TutoringRecordServiceTest {

    private static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");
    private static final Long TEACHER_ID = 1L;
    private static final Long TUTORING_ID = 10L;
    private static final Long SCHEDULE_ID = 31L;
    private static final Long TEXTBOOK_ID = 11L;
    private static final Long SESSION_ID = 1201L;
    // 고정 Clock의 오늘. 성공 테스트가 오늘 날짜를 기록하므로 '오늘은 통과'도 함께 확인된다.
    private static final LocalDate WEDNESDAY = LocalDate.of(2026, 9, 30);

    @Mock private TutoringRepository tutoringRepository;
    @Mock private TutoringScheduleRepository tutoringScheduleRepository;
    @Mock private RecordLessonFinder recordLessonFinder;
    @Mock private TextbookRepository textbookRepository;
    @Mock private TutoringPolicyRepository tutoringPolicyRepository;
    @Mock private CycleRepository cycleRepository;
    @Mock private SessionRepository sessionRepository;
    @Mock private SessionRecordRepository sessionRecordRepository;
    @Mock private SessionProgressRepository sessionProgressRepository;
    @Mock private SettlementService settlementService;
    @Mock private SettlementReportRepository settlementReportRepository;
    @Mock private SettlementReportGenerator settlementReportGenerator;

    private TutoringRecordService tutoringRecordService;

    private Tutoring tutoring;
    private TutoringSchedule schedule;
    private Textbook textbook;
    private Cycle cycle;

    @BeforeEach
    void setUp() {
        Clock clock = Clock.fixed(WEDNESDAY.atStartOfDay(SEOUL).toInstant(), SEOUL);
        tutoringRecordService = new TutoringRecordService(tutoringRepository, tutoringScheduleRepository,
                recordLessonFinder, textbookRepository, tutoringPolicyRepository, cycleRepository, sessionRepository,
                sessionRecordRepository, sessionProgressRepository, settlementService, settlementReportRepository,
                settlementReportGenerator, clock);

        TeacherProfile teacher = withId(TeacherProfile.create(
                User.createTeacher(Provider.KAKAO, "kakao-1", "teacher@sudam.app"),
                "한서윤", List.of(Subject.MATH), null), TEACHER_ID);
        tutoring = withId(tutoringOf(teacher), TUTORING_ID);
        schedule = withId(scheduleOf(tutoring), SCHEDULE_ID);
        textbook = withId(Textbook.builder().tutoring(tutoring).name("개념원리")
                .progressUnit(ProgressUnit.SECTION).build(), TEXTBOOK_ID);
        cycle = withId(Cycle.open(tutoring, 1, LocalDateTime.of(2026, 9, 1, 0, 0)), 88L);
    }

    @Test
    @DisplayName("정규 수업을 기록하면 회차 · 기록 · 진도를 저장하고 사이클 진행 현황을 돌려준다")
    void 정규_수업_기록_성공() {
        // given
        List<Session> saved = givenRegularLessonSaved();
        given(settlementService.settleIfReached(TUTORING_ID)).willReturn(SettlementResult.notSettled());
        givenSettlementSessionCount(8);

        // when
        SaveRecordResponse response = tutoringRecordService.save(TEACHER_ID, TUTORING_ID, request(WEDNESDAY, 7, 7));

        // then
        assertThat(response.sessionId()).isEqualTo(1198L);
        assertThat(response.noInCycle()).isEqualTo(2);
        assertThat(response.cycle()).isEqualTo(new SaveRecordResponse.CycleSummary(1, 2, 8));
        assertThat(response.settlement()).isEqualTo(new SaveRecordResponse.Settlement(false, null, null, null));
        assertThat(saved.get(0).getCycle()).isSameAs(cycle);
        assertThat(saved.get(0).getSchedule()).isSameAs(schedule);
        verify(sessionRecordRepository).save(any(SessionRecord.class));
        verify(sessionProgressRepository).saveAll(anyList());
    }

    @Test
    @DisplayName("교재를 모두 [안 함]으로 두고 진도를 빼고 보내도(null) 진도 없이 기록을 저장한다")
    void 진도_없이_기록_성공() {
        // given: 교재 조회는 빈 목록으로 불리므로 교재를 준비하지 않는다
        givenRegularLesson(WEDNESDAY);
        givenInProgressCycle();
        given(tutoringScheduleRepository.getReferenceById(SCHEDULE_ID)).willReturn(schedule);
        givenNewSessionSaved();
        given(settlementService.settleIfReached(TUTORING_ID)).willReturn(SettlementResult.notSettled());
        givenSettlementSessionCount(8);
        SaveRecordRequest noProgress = new SaveRecordRequest(null, SCHEDULE_ID, WEDNESDAY, null, null,
                Understanding.HIGH, HomeworkResult.DONE, "7강 예습", null);

        // when
        SaveRecordResponse response = tutoringRecordService.save(TEACHER_ID, TUTORING_ID, noProgress);

        // then
        assertThat(noProgress.progress()).isEmpty();
        assertThat(response.sessionId()).isEqualTo(1198L);
        verify(sessionRecordRepository).save(any(SessionRecord.class));
        verify(sessionProgressRepository).saveAll(List.of());
    }

    @Test
    @DisplayName("보강 회차를 sessionId로 기록하면 새 행 없이 그 행이 완료 · 인정 · 진행 중 사이클 회차가 되고 시각은 그대로다")
    void 보강_회차_기록_성공() {
        // given
        givenTutoring();
        LessonSlot slot = new LessonSlot(TUTORING_ID, SESSION_ID, null, null, WEDNESDAY, LocalTime.of(16, 0),
                LocalTime.of(17, 30), SessionType.MAKEUP, SessionStatus.SCHEDULED, null, null, false);
        given(recordLessonFinder.find(tutoring, LessonRef.ofSession(SESSION_ID))).willReturn(slot);
        givenTextbook();
        givenInProgressCycle();
        Session makeup = withId(Session.scheduleMakeup(tutoring, WEDNESDAY, LocalTime.of(16, 0),
                LocalTime.of(17, 30)), SESSION_ID);
        given(sessionRepository.findById(SESSION_ID)).willReturn(Optional.of(makeup));
        Session previous = Session.completeRegular(tutoring, cycle, schedule, WEDNESDAY.minusWeeks(1));
        given(sessionRepository.findRecognizedInCycle(88L)).willReturn(List.of(previous, makeup));
        given(settlementService.settleIfReached(TUTORING_ID)).willReturn(SettlementResult.notSettled());
        givenSettlementSessionCount(8);

        // when
        SaveRecordResponse response = tutoringRecordService.save(TEACHER_ID, TUTORING_ID,
                sessionRequest(SESSION_ID));

        // then
        assertThat(response.sessionId()).isEqualTo(SESSION_ID);
        assertThat(response.noInCycle()).isEqualTo(2);
        assertThat(response.cycle()).isEqualTo(new SaveRecordResponse.CycleSummary(1, 2, 8));
        assertThat(makeup.getStatus()).isEqualTo(SessionStatus.COMPLETED);
        assertThat(makeup.getIsRecognized()).isTrue();
        assertThat(makeup.getCycle()).isSameAs(cycle);
        assertThat(makeup.getSessionType()).isEqualTo(SessionType.MAKEUP);
        assertThat(makeup.getStartTime()).isEqualTo(LocalTime.of(16, 0));
        verify(sessionRepository, never()).save(any());
        verify(sessionRecordRepository).save(any(SessionRecord.class));
    }

    @Test
    @DisplayName("recordDate만 보내면 EXTRA · 일정 없음 · 인정 회차로 진행 중 사이클에 저장한다")
    void 추가_회차_기록_성공() {
        // given
        LocalDate monday = WEDNESDAY.minusDays(2);
        givenTutoring();
        givenTextbook();
        givenInProgressCycle();
        List<Session> saved = givenNewSessionSaved();
        given(settlementService.settleIfReached(TUTORING_ID)).willReturn(SettlementResult.notSettled());
        givenSettlementSessionCount(8);

        // when
        SaveRecordResponse response = tutoringRecordService.save(TEACHER_ID, TUTORING_ID, extraRequest(monday));

        // then
        Session extra = saved.get(0);
        assertThat(response.sessionId()).isEqualTo(1198L);
        assertThat(extra.getSessionType()).isEqualTo(SessionType.EXTRA);
        assertThat(extra.getSchedule()).isNull();
        assertThat(extra.getOriginalDate()).isNull();
        assertThat(extra.getSessionDate()).isEqualTo(monday);
        assertThat(extra.getStartTime()).isNull();
        assertThat(extra.getStatus()).isEqualTo(SessionStatus.COMPLETED);
        assertThat(extra.getIsRecognized()).isTrue();
        assertThat(extra.getCycle()).isSameAs(cycle);
        verify(recordLessonFinder).checkNotBeforeStart(tutoring, monday);
        verify(recordLessonFinder).checkNotSettled(tutoring, monday);
        verify(recordLessonFinder, never()).find(any(), any());
    }

    @Test
    @DisplayName("추가 회차 날짜에 이미 기록한 회차가 있으면 RECORD409_7이고 저장하지 않는다 (두 번 눌러도 인정 회차는 하나)")
    void 추가_회차_같은_날_기록_있음() {
        // given
        LocalDate monday = WEDNESDAY.minusDays(2);
        givenTutoring();
        given(sessionRepository.existsByTutoringIdAndSessionDateAndStatus(TUTORING_ID, monday, SessionStatus.COMPLETED))
                .willReturn(true);

        // when & then
        assertRecordError(TEACHER_ID, extraRequest(monday), "RECORD409_7");
        verify(sessionRepository, never()).save(any());
    }

    @Test
    @DisplayName("추가 회차의 recordDate가 미래면 RECORD400_2이고 저장하지 않는다")
    void 추가_회차_미래_날짜() {
        givenTutoring();
        assertRecordError(TEACHER_ID, extraRequest(WEDNESDAY.plusDays(1)), "RECORD400_2");
        verify(sessionRepository, never()).save(any());
    }

    @Test
    @DisplayName("[그 수업으로] 회차 참조 + recordDate면 original_date는 예정일, session_date는 기록 날짜로 저장한다")
    void 그_수업으로_기록_성공() {
        // given: 예정일은 내일(목), 오늘(수) 당겨서 수업했다
        LocalDate thursday = WEDNESDAY.plusDays(1);
        givenRegularLesson(thursday);
        givenTextbook();
        givenInProgressCycle();
        given(tutoringScheduleRepository.getReferenceById(SCHEDULE_ID)).willReturn(schedule);
        List<Session> saved = givenNewSessionSaved();
        given(settlementService.settleIfReached(TUTORING_ID)).willReturn(SettlementResult.notSettled());
        givenSettlementSessionCount(8);

        // when
        tutoringRecordService.save(TEACHER_ID, TUTORING_ID, movedRequest(thursday, WEDNESDAY));

        // then
        Session moved = saved.get(0);
        assertThat(moved.getSessionType()).isEqualTo(SessionType.REGULAR);
        assertThat(moved.getSchedule()).isSameAs(schedule);
        assertThat(moved.getOriginalDate()).isEqualTo(thursday);
        assertThat(moved.getSessionDate()).isEqualTo(WEDNESDAY);
        verify(recordLessonFinder).checkMovable(eq(tutoring), any(LessonSlot.class), eq(WEDNESDAY));
    }

    @Test
    @DisplayName("[그 수업으로] 검사에서 막히면 그 코드를 그대로 돌려주고 저장하지 않는다")
    void 그_수업으로_검사_실패() {
        // given
        LocalDate saturday = WEDNESDAY.minusDays(4);
        givenRegularLesson(WEDNESDAY);
        willThrow(new RecordException(RecordErrorCode.LESSON_NOT_MOVABLE))
                .given(recordLessonFinder).checkMovable(eq(tutoring), any(LessonSlot.class), eq(saturday));

        // when & then
        assertRecordError(TEACHER_ID, movedRequest(WEDNESDAY, saturday), "RECORD400_4");
        verify(sessionRepository, never()).save(any());
    }

    @Test
    @DisplayName("다른 선생님의 과외면 RECORD404_1")
    void 다른_선생님_과외() {
        givenTutoring();
        assertRecordError(2L, request(WEDNESDAY, 7, 7), "RECORD404_1");
    }

    @Test
    @DisplayName("회차 검사(RecordLessonFinder)에서 막히면 그 코드를 그대로 돌려주고 아무것도 저장하지 않는다")
    void 회차_검사_실패() {
        givenTutoring();
        given(recordLessonFinder.find(tutoring, LessonRef.ofSchedule(SCHEDULE_ID, WEDNESDAY)))
                .willThrow(new RecordException(RecordErrorCode.ALREADY_CANCELED));

        assertRecordError(TEACHER_ID, request(WEDNESDAY, 7, 7), "RECORD409_3");
        verify(sessionRepository, never()).save(any());
    }

    @Test
    @DisplayName("고정 Clock의 오늘보다 뒤의 회차면 RECORD400_2")
    void 미래_날짜() {
        LocalDate tomorrow = WEDNESDAY.plusDays(1);
        givenRegularLesson(tomorrow);
        assertRecordError(TEACHER_ID, request(tomorrow, 7, 7), "RECORD400_2");
    }

    @Test
    @DisplayName("시작 진도가 끝 진도보다 크면 RECORD400_3")
    void 진도_범위_역전() {
        givenRegularLesson(WEDNESDAY);
        assertRecordError(TEACHER_ID, request(WEDNESDAY, 8, 7), "RECORD400_3");
    }

    @Test
    @DisplayName("이 과외의 교재가 아니면 RECORD404_3")
    void 다른_과외_교재() {
        givenRegularLesson(WEDNESDAY);
        given(textbookRepository.findAllById(List.of(TEXTBOOK_ID))).willReturn(List.of());
        assertRecordError(TEACHER_ID, request(WEDNESDAY, 7, 7), "RECORD404_3");
    }

    @Test
    @DisplayName("정산 회차를 채우면 정산 결과(사이클 · 리포트 · 청구 ID)를 응답에 싣고, 현황은 닫은 사이클 기준이다")
    void 정산_회차_도달() {
        // given
        givenRegularLessonSaved();
        givenSettlementSessionCount(2);
        given(settlementService.settleIfReached(TUTORING_ID)).willReturn(SettlementResult.settled(88L, 21L, 301L));

        // when
        SaveRecordResponse response = tutoringRecordService.save(TEACHER_ID, TUTORING_ID, request(WEDNESDAY, 7, 7));

        // then
        assertThat(response.noInCycle()).isEqualTo(2);
        assertThat(response.cycle()).isEqualTo(new SaveRecordResponse.CycleSummary(1, 2, 2));
        assertThat(response.settlement()).isEqualTo(new SaveRecordResponse.Settlement(true, 88L, 21L, 301L));
    }

    @Test
    @DisplayName("진행 중 사이클이 없으면 RECORD409_2")
    void 진행_중_사이클_없음() {
        givenRegularLesson(WEDNESDAY);
        givenTextbook();
        given(cycleRepository.findByTutoringIdAndStatus(TUTORING_ID, CycleStatus.IN_PROGRESS))
                .willReturn(Optional.empty());
        assertRecordError(TEACHER_ID, request(WEDNESDAY, 7, 7), "RECORD409_2");
    }

    @Test
    @DisplayName("기록을 고치면 기록 값을 바꾸고 진도를 지운 뒤 요청대로 다시 저장한다")
    void 기록_수정_성공() {
        // given
        Session session = givenRecordedSession();
        SessionRecord record = SessionRecord.create(session, Understanding.HIGH, HomeworkResult.DONE, "7강 예습", null);
        given(sessionRecordRepository.findBySessionId(SESSION_ID)).willReturn(Optional.of(record));
        givenTextbook();

        // when
        UpdateRecordResponse response = tutoringRecordService.update(TEACHER_ID, SESSION_ID, updateRequest(8, 9));

        // then
        assertThat(response).isEqualTo(new UpdateRecordResponse(SESSION_ID, false));
        assertThat(record.getUnderstanding()).isEqualTo(Understanding.LOW);
        assertThat(record.getPreviousHomeworkResult()).isEqualTo(HomeworkResult.PARTIAL);
        assertThat(record.getNextHomework()).isEqualTo("9강 복습");
        assertThat(record.getObservationMemo()).isEqualTo("집중이 흐트러짐");
        // 같은 교재 행이 유니크 제약에 걸리지 않도록 지운 뒤에 저장해야 한다.
        InOrder inOrder = inOrder(sessionProgressRepository);
        inOrder.verify(sessionProgressRepository).deleteAllBySessionId(SESSION_ID);
        inOrder.verify(sessionProgressRepository).saveAll(anyList());
        // 진행 중 사이클이라 리포트가 없으면 재계산하지 않는다.
        verify(settlementReportGenerator, never()).recalculate(any());
        // 진도만 바뀌어도 recordChanged에 잡히도록 기록 행의 수정 시각을 고정 Clock의 지금으로 갱신한다.
        verify(sessionRecordRepository).touchUpdatedAt(record.getId(), WEDNESDAY.atStartOfDay());
    }

    @Test
    @DisplayName("발송 전 리포트가 있는 사이클의 기록을 고치면 리포트를 다시 계산하고 코멘트 확인을 해제한다")
    void 기록_수정_발송_전_리포트_재계산() {
        // given
        Session session = givenRecordedSession();
        given(sessionRecordRepository.findBySessionId(SESSION_ID)).willReturn(Optional.of(
                SessionRecord.create(session, Understanding.HIGH, HomeworkResult.DONE, null, null)));
        givenTextbook();
        SettlementReport report = SettlementReport.builder().tutoring(tutoring).cycle(cycle).build();
        report.reviewComment("이번 달도 잘 따라왔어요.", LocalDateTime.of(2026, 9, 30, 20, 0));
        given(settlementReportRepository.findByCycleIdForUpdate(88L)).willReturn(Optional.of(report));

        // when
        UpdateRecordResponse response = tutoringRecordService.update(TEACHER_ID, SESSION_ID, updateRequest(8, 9));

        // then
        assertThat(response).isEqualTo(new UpdateRecordResponse(SESSION_ID, true));
        // 코멘트는 그대로 두고 확인만 풀어, 바뀐 통계를 보고 다시 확인해야 발송할 수 있다.
        assertThat(report.isCommentReviewed()).isFalse();
        assertThat(report.getComment()).isEqualTo("이번 달도 잘 따라왔어요.");
        // 바뀐 기록으로 계산해야 하므로 진도를 다시 저장한 뒤에 재계산한다.
        InOrder inOrder = inOrder(sessionProgressRepository, settlementReportGenerator);
        inOrder.verify(sessionProgressRepository).saveAll(anyList());
        inOrder.verify(settlementReportGenerator).recalculate(report);
    }

    @Test
    @DisplayName("발송한 리포트가 있는 사이클의 기록을 고치면 기록만 바꾸고 리포트는 다시 계산하지 않는다")
    void 기록_수정_발송한_리포트_그대로() {
        // given
        Session session = givenRecordedSession();
        SessionRecord record = SessionRecord.create(session, Understanding.HIGH, HomeworkResult.DONE, null, null);
        given(sessionRecordRepository.findBySessionId(SESSION_ID)).willReturn(Optional.of(record));
        givenTextbook();
        SettlementReport report = SettlementReport.builder().tutoring(tutoring).cycle(cycle).build();
        LocalDateTime sentAt = LocalDateTime.of(2026, 9, 30, 20, 0);
        report.reviewComment("이번 달도 잘 따라왔어요.", sentAt);
        report.markSent(sentAt);
        given(settlementReportRepository.findByCycleIdForUpdate(88L)).willReturn(Optional.of(report));

        // when
        UpdateRecordResponse response = tutoringRecordService.update(TEACHER_ID, SESSION_ID, updateRequest(8, 9));

        // then
        assertThat(response).isEqualTo(new UpdateRecordResponse(SESSION_ID, false));
        assertThat(record.getUnderstanding()).isEqualTo(Understanding.LOW);
        verify(settlementReportGenerator, never()).recalculate(any());
        // 보낸 내용은 고정이라 확인 상태도 그대로다.
        assertThat(report.isCommentReviewed()).isTrue();
    }

    @Test
    @DisplayName("회차가 없거나 다른 선생님 과외의 회차면 RECORD404_4")
    void 기록_수정_회차_없음() {
        // given
        givenRecordedSession();

        // when & then
        assertUpdateError(2L, updateRequest(8, 9), "RECORD404_4");
    }

    @Test
    @DisplayName("종료한 과외의 기록을 고치면 TUTORING409_2이고 기록을 조회하지 않는다")
    void 기록_수정_종료_과외() {
        // given
        givenRecordedSession();
        tutoring.end(LocalDateTime.of(2026, 10, 1, 12, 0));

        // when & then
        assertThatThrownBy(() -> tutoringRecordService.update(TEACHER_ID, SESSION_ID, updateRequest(8, 9)))
                .isInstanceOf(ProjectException.class)
                .extracting(e -> ((ProjectException) e).getErrorCode().getCode())
                .isEqualTo("TUTORING409_2");
        verify(sessionRecordRepository, never()).findBySessionId(any());
    }

    @Test
    @DisplayName("기록하지 않은 회차(보강 예정 · 휴강)면 RECORD409_6")
    void 기록_수정_기록_없음() {
        // given
        givenRecordedSession();
        given(sessionRecordRepository.findBySessionId(SESSION_ID)).willReturn(Optional.empty());

        // when & then
        assertUpdateError(TEACHER_ID, updateRequest(8, 9), "RECORD409_6");
    }

    @Test
    @DisplayName("고친 진도의 시작이 끝보다 크면 RECORD400_3이고 진도를 지우지 않는다")
    void 기록_수정_진도_범위_역전() {
        // given
        givenRecordedSession();
        given(sessionRecordRepository.findBySessionId(SESSION_ID)).willReturn(Optional.of(
                SessionRecord.create(null, Understanding.HIGH, HomeworkResult.DONE, null, null)));

        // when & then
        assertUpdateError(TEACHER_ID, updateRequest(9, 8), "RECORD400_3");
        verify(sessionProgressRepository, never()).deleteAllBySessionId(any());
    }

    // 기록한 정규 회차(ID 1201)를 회차 조회로 돌려주는 상태.
    private Session givenRecordedSession() {
        Session session = withId(Session.completeRegular(tutoring, cycle, schedule, WEDNESDAY), SESSION_ID);
        given(sessionRepository.findById(SESSION_ID)).willReturn(Optional.of(session));
        return session;
    }

    private void assertUpdateError(Long teacherId, UpdateRecordRequest request, String code) {
        assertThatThrownBy(() -> tutoringRecordService.update(teacherId, SESSION_ID, request))
                .isInstanceOf(RecordException.class)
                .extracting(e -> ((ProjectException) e).getErrorCode().getCode())
                .isEqualTo(code);
    }

    private static UpdateRecordRequest updateRequest(int start, int end) {
        return new UpdateRecordRequest(List.of(new ProgressRequest(TEXTBOOK_ID, start, end)),
                Understanding.LOW, HomeworkResult.PARTIAL, "9강 복습", "집중이 흐트러짐");
    }

    private void givenTutoring() {
        given(tutoringRepository.findByIdForUpdate(TUTORING_ID)).willReturn(Optional.of(tutoring));
    }

    // 과외 조회와 회차 검사를 통과한 저장 전 정규 회차.
    private void givenRegularLesson(LocalDate date) {
        givenTutoring();
        LessonSlot planned = new LessonSlot(TUTORING_ID, null, SCHEDULE_ID, date, date, LocalTime.of(18, 0),
                LocalTime.of(19, 30), SessionType.REGULAR, SessionStatus.SCHEDULED, null, null, false);
        given(recordLessonFinder.find(tutoring, LessonRef.ofSchedule(SCHEDULE_ID, date))).willReturn(planned);
    }

    // 정규 회차를 새 행(ID 1198)으로 저장하고, 사이클에 앞선 인정 회차 1개가 있는 상태. 저장된 행 목록을 돌려준다.
    private List<Session> givenRegularLessonSaved() {
        givenRegularLesson(WEDNESDAY);
        givenTextbook();
        givenInProgressCycle();
        given(tutoringScheduleRepository.getReferenceById(SCHEDULE_ID)).willReturn(schedule);
        List<Session> saved = new ArrayList<>();
        given(sessionRepository.save(any(Session.class))).willAnswer(invocation -> {
            Session session = withId(invocation.<Session>getArgument(0), 1198L);
            saved.add(session);
            return session;
        });
        Session previous = Session.completeRegular(tutoring, cycle, schedule, WEDNESDAY.minusWeeks(1));
        given(sessionRepository.findRecognizedInCycle(88L)).willAnswer(invocation -> List.of(previous, saved.get(0)));
        return saved;
    }

    // 새 회차 행을 ID 1198로 저장하고, 사이클 인정 회차는 그 행 하나다. 저장된 행 목록을 돌려준다.
    private List<Session> givenNewSessionSaved() {
        List<Session> saved = new ArrayList<>();
        given(sessionRepository.save(any(Session.class))).willAnswer(invocation -> {
            Session session = withId(invocation.<Session>getArgument(0), 1198L);
            saved.add(session);
            return session;
        });
        given(sessionRepository.findRecognizedInCycle(88L)).willAnswer(invocation -> List.copyOf(saved));
        return saved;
    }

    private void givenTextbook() {
        given(textbookRepository.findAllById(List.of(TEXTBOOK_ID))).willReturn(List.of(textbook));
    }

    private void givenInProgressCycle() {
        given(cycleRepository.findByTutoringIdAndStatus(TUTORING_ID, CycleStatus.IN_PROGRESS))
                .willReturn(Optional.of(cycle));
    }

    private void givenSettlementSessionCount(int count) {
        TutoringPolicy policy = mock(TutoringPolicy.class);
        given(policy.getEffectiveCycleNo()).willReturn(1);
        given(policy.getSettlementSessionCnt()).willReturn(count);
        given(tutoringPolicyRepository.findAllByTutoringId(TUTORING_ID)).willReturn(List.of(policy));
    }

    private void assertRecordError(Long teacherId, SaveRecordRequest request, String code) {
        assertThatThrownBy(() -> tutoringRecordService.save(teacherId, TUTORING_ID, request))
                .isInstanceOf(RecordException.class)
                .extracting(e -> ((ProjectException) e).getErrorCode().getCode())
                .isEqualTo(code);
    }

    // 저장 전 정규 회차 요청 (scheduleId + originalDate).
    private static SaveRecordRequest request(LocalDate date, int start, int end) {
        return new SaveRecordRequest(null, SCHEDULE_ID, date, null,
                List.of(new ProgressRequest(TEXTBOOK_ID, start, end)),
                Understanding.HIGH, HomeworkResult.DONE, "7강 예습", null);
    }

    // [추가 회차로] 요청 (recordDate만).
    private static SaveRecordRequest extraRequest(LocalDate recordDate) {
        return new SaveRecordRequest(null, null, null, recordDate,
                List.of(new ProgressRequest(TEXTBOOK_ID, 7, 7)),
                Understanding.HIGH, HomeworkResult.DONE, "7강 예습", null);
    }

    // [그 수업으로] 요청 (scheduleId + originalDate + recordDate).
    private static SaveRecordRequest movedRequest(LocalDate originalDate, LocalDate recordDate) {
        return new SaveRecordRequest(null, SCHEDULE_ID, originalDate, recordDate,
                List.of(new ProgressRequest(TEXTBOOK_ID, 7, 7)),
                Understanding.HIGH, HomeworkResult.DONE, "7강 예습", null);
    }

    // 저장된 회차 요청 (sessionId).
    private static SaveRecordRequest sessionRequest(Long sessionId) {
        return new SaveRecordRequest(sessionId, null, null, null,
                List.of(new ProgressRequest(TEXTBOOK_ID, 7, 7)),
                Understanding.HIGH, HomeworkResult.DONE, "7강 예습", null);
    }

    private static Tutoring tutoringOf(TeacherProfile teacher) {
        return Tutoring.builder().teacher(teacher).subjects(List.of(Subject.MATH))
                .studentName("김민준").gradeLevel(8).gradeSchoolYear(2026).build();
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
