package com.sudam.domain.record.service;

import com.sudam.domain.cycle.entity.Cycle;
import com.sudam.domain.record.dto.request.SaveRecordRequest;
import com.sudam.domain.record.dto.request.SaveRecordRequest.ProgressRequest;
import com.sudam.domain.record.dto.request.UpdateRecordRequest;
import com.sudam.domain.record.dto.response.SaveRecordResponse;
import com.sudam.domain.record.dto.response.UpdateRecordResponse;
import com.sudam.domain.record.entity.SessionProgress;
import com.sudam.domain.record.entity.SessionRecord;
import com.sudam.domain.record.enums.HomeworkResult;
import com.sudam.domain.record.enums.Understanding;
import com.sudam.domain.record.exception.RecordException;
import com.sudam.domain.report.entity.SettlementReport;
import com.sudam.domain.report.entity.SettlementReportProgress;
import com.sudam.domain.report.service.SettlementReportGenerator;
import com.sudam.domain.session.entity.Session;
import com.sudam.domain.session.enums.SessionStatus;
import com.sudam.domain.session.enums.SessionType;
import com.sudam.domain.session.service.LessonCalendar;
import com.sudam.domain.session.service.SessionCycleReader;
import com.sudam.domain.settlement.dto.SettlementResult;
import com.sudam.domain.settlement.service.SettlementService;
import com.sudam.domain.tutoring.entity.Textbook;
import com.sudam.domain.tutoring.entity.Tutoring;
import com.sudam.domain.tutoring.entity.TutoringPolicy;
import com.sudam.domain.tutoring.entity.TutoringSchedule;
import com.sudam.domain.tutoring.enums.PaymentTiming;
import com.sudam.domain.tutoring.enums.ProgressUnit;
import com.sudam.domain.user.entity.TeacherProfile;
import com.sudam.domain.user.entity.User;
import com.sudam.domain.user.enums.Provider;
import com.sudam.domain.user.enums.Subject;
import com.sudam.global.config.ClockConfig;
import com.sudam.global.config.JpaConfig;
import com.sudam.global.exception.ProjectException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.BDDMockito.given;

/**
 * 저장된 예정 회차(보강)를 기록하는 흐름을 실제 MySQL로 확인한다. 새 행 없이 그 행이 바뀌는지,
 * 인정 회차 조회(JPQL) 전 자동 flush로 바뀐 행이 순번 · 인정 수에 들어가는지, 정산 날짜 집계 쿼리로 막히는지를 본다.
 * 정산 자체는 이 테스트의 관심사가 아니라 SettlementService를 mock으로 둔다. 각 테스트는 롤백된다.
 */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import({JpaConfig.class, ClockConfig.class, LessonCalendar.class, RecordLessonFinder.class,
        TutoringRecordService.class, SettlementReportGenerator.class, SessionCycleReader.class})
@DisplayName("TutoringRecordService 저장 회차 기록 (MySQL)")
class TutoringRecordServiceIntegrationTest {

    @Autowired private TestEntityManager em;
    @Autowired private TutoringRecordService tutoringRecordService;
    @Autowired private Clock clock;

    @MockitoBean private SettlementService settlementService;

    private LocalDate today;
    private Long teacherId;
    private Tutoring tutoring;
    private TutoringSchedule schedule;
    private Textbook textbook;

    @BeforeEach
    void setUp() {
        today = LocalDate.now(clock);
        LocalDate start = today.minusWeeks(5);
        User user = em.persist(User.createTeacher(Provider.KAKAO, "record-save-it", "record-save@sudam.app"));
        teacherId = user.getId();
        TeacherProfile teacher = em.persist(TeacherProfile.create(user, "한서윤", List.of(Subject.ENGLISH), null));
        tutoring = em.persist(Tutoring.builder().teacher(teacher).subjects(List.of(Subject.ENGLISH))
                .studentName("윤서아").gradeLevel(9).gradeSchoolYear(today.getYear()).build());
        schedule = em.persist(TutoringSchedule.builder().tutoring(tutoring)
                .dayOfWeek(today.getDayOfWeek().getValue())
                .startTime(LocalTime.of(18, 0)).endTime(LocalTime.of(19, 30)).effectiveFrom(start).build());
        textbook = em.persist(Textbook.builder().tutoring(tutoring).name("수능특강 영어")
                .progressUnit(ProgressUnit.CUSTOM).customUnitLabel("강").build());
        em.persist(TutoringPolicy.builder().tutoring(tutoring).effectiveCycleNo(1).settlementSessionCnt(8)
                .paymentTiming(PaymentTiming.POSTPAID).tuitionFee(320_000).bankName("국민")
                .accountNumber("123-456-789012").accountHolder("한서윤").build());
        given(settlementService.settleIfReached(tutoring.getId())).willReturn(SettlementResult.notSettled());
    }

    @Test
    @DisplayName("보강 회차를 sessionId로 기록하면 새 행 없이 그 행이 완료 · 인정 회차가 되고 사이클 인정 수가 +1이다")
    void 보강_회차_기록() {
        // given: 2주 전 정규 기록 1건(인정 1), 1주 전 보강 예정 회차
        Cycle cycle = em.persist(Cycle.open(tutoring, 1, today.minusWeeks(5).atStartOfDay()));
        em.persist(Session.completeRegular(tutoring, cycle, schedule, today.minusWeeks(2)));
        Session makeup = em.persist(Session.scheduleMakeup(tutoring, today.minusWeeks(1),
                LocalTime.of(16, 0), LocalTime.of(17, 30)));
        clearContext();
        long sessionsBefore = countSessions();

        // when
        SaveRecordResponse response = tutoringRecordService.save(teacherId, tutoring.getId(),
                sessionRequest(makeup.getId()));
        clearContext();

        // then
        assertThat(response.sessionId()).isEqualTo(makeup.getId());
        assertThat(response.noInCycle()).isEqualTo(2);
        assertThat(response.cycle()).isEqualTo(new SaveRecordResponse.CycleSummary(1, 2, 8));
        assertThat(countSessions()).isEqualTo(sessionsBefore);

        Session recorded = em.find(Session.class, makeup.getId());
        assertThat(recorded.getStatus()).isEqualTo(SessionStatus.COMPLETED);
        assertThat(recorded.getIsRecognized()).isTrue();
        assertThat(recorded.getCycle().getId()).isEqualTo(cycle.getId());
        assertThat(recorded.getSessionType()).isEqualTo(SessionType.MAKEUP);
        assertThat(recorded.getSessionDate()).isEqualTo(today.minusWeeks(1));
        assertThat(recorded.getStartTime()).isEqualTo(LocalTime.of(16, 0));
        Long recordCount = em.getEntityManager()
                .createQuery("select count(r) from SessionRecord r where r.session.id = :id", Long.class)
                .setParameter("id", makeup.getId())
                .getSingleResult();
        assertThat(recordCount).isEqualTo(1L);
    }

    @Test
    @DisplayName("정산된 사이클의 마지막 인정 날짜에 있는 보강 회차를 기록하면 RECORD409_4이다")
    void 정산된_날짜() {
        // given: 1사이클을 3주 전 기록으로 정산하고 2사이클 진행 중. 같은 날짜의 보강 예정 회차
        LocalDate settledDate = today.minusWeeks(3);
        Cycle settled = em.persist(Cycle.open(tutoring, 1, today.minusWeeks(5).atStartOfDay()));
        em.persist(Session.completeRegular(tutoring, settled, schedule, settledDate));
        settled.settle(settledDate.atTime(20, 0));
        em.flush(); // 진행 중 사이클은 과외당 1개라, 새 사이클을 넣기 전에 정산 상태를 먼저 반영한다
        em.persist(Cycle.open(tutoring, 2, settledDate.atTime(20, 0)));
        Session makeup = em.persist(Session.scheduleMakeup(tutoring, settledDate,
                LocalTime.of(16, 0), LocalTime.of(17, 30)));
        clearContext();

        // when & then
        assertThatThrownBy(() -> tutoringRecordService.save(teacherId, tutoring.getId(),
                sessionRequest(makeup.getId())))
                .isInstanceOf(RecordException.class)
                .extracting(e -> ((ProjectException) e).getErrorCode().getCode())
                .isEqualTo("RECORD409_4");
    }

    @Test
    @DisplayName("같은 교재의 진도를 고쳐도 유니크 제약에 걸리지 않고 진도 행이 새 값 1개로 바뀐다")
    void 기록_수정_같은_교재_진도_교체() {
        // given: 1주 전 정규 기록 (교재 진도 6~7)
        Cycle cycle = em.persist(Cycle.open(tutoring, 1, today.minusWeeks(5).atStartOfDay()));
        Session session = em.persist(Session.completeRegular(tutoring, cycle, schedule, today.minusWeeks(1)));
        em.persist(SessionRecord.create(session, Understanding.HIGH, HomeworkResult.DONE, "7강 예습", null));
        em.persist(SessionProgress.create(session, textbook, 6, 7));
        clearContext();

        // when
        tutoringRecordService.update(teacherId, session.getId(), new UpdateRecordRequest(
                List.of(new ProgressRequest(textbook.getId(), 6, 8)),
                Understanding.LOW, HomeworkResult.PARTIAL, "8강 예습", null));
        clearContext();

        // then
        List<SessionProgress> progress = em.getEntityManager()
                .createQuery("select p from SessionProgress p where p.session.id = :id", SessionProgress.class)
                .setParameter("id", session.getId())
                .getResultList();
        assertThat(progress).extracting(SessionProgress::getEndPosition).containsExactly(8);
    }

    @Test
    @DisplayName("기록 값은 그대로 두고 진도만 고쳐도 기록 행의 수정 시각이 바뀐다")
    void 기록_수정_진도만_고쳐도_수정_시각_갱신() {
        // given: 1주 전 정규 기록 (교재 진도 6~7)
        Cycle cycle = em.persist(Cycle.open(tutoring, 1, today.minusWeeks(5).atStartOfDay()));
        Session session = em.persist(Session.completeRegular(tutoring, cycle, schedule, today.minusWeeks(1)));
        SessionRecord record = em.persist(
                SessionRecord.create(session, Understanding.HIGH, HomeworkResult.DONE, "7강 예습", null));
        em.persist(SessionProgress.create(session, textbook, 6, 7));
        clearContext();
        LocalDateTime before = em.find(SessionRecord.class, record.getId()).getUpdatedAt();
        clearContext();

        // when: 기록 값은 같고 진도만 6~8로 고친다
        tutoringRecordService.update(teacherId, session.getId(), new UpdateRecordRequest(
                List.of(new ProgressRequest(textbook.getId(), 6, 8)),
                Understanding.HIGH, HomeworkResult.DONE, "7강 예습", null));
        clearContext();

        // then: 기록 행에 바뀐 값이 없어도 updated_at이 늦어져야 recordChanged 비교에 잡힌다
        assertThat(em.find(SessionRecord.class, record.getId()).getUpdatedAt()).isAfter(before);
    }

    @Test
    @DisplayName("발송 전 리포트가 있는 기록을 고치면 리포트 수행률 · 이해도 · 진도 표가 새 기록 기준으로 바뀐다")
    void 기록_수정_발송_전_리포트_재계산() {
        // given: 1사이클 2회차(숙제 DONE · DONE, 진도 1~5 · 6~7)로 정산한 발송 전 리포트 (수행률 100, 진도 1강~7강)
        Cycle cycle = em.persist(Cycle.open(tutoring, 1, today.minusWeeks(5).atStartOfDay()));
        Session first = em.persist(Session.completeRegular(tutoring, cycle, schedule, today.minusWeeks(2)));
        Session second = em.persist(Session.completeRegular(tutoring, cycle, schedule, today.minusWeeks(1)));
        em.persist(SessionRecord.create(first, Understanding.HIGH, HomeworkResult.DONE, null, null));
        em.persist(SessionRecord.create(second, Understanding.HIGH, HomeworkResult.DONE, null, null));
        em.persist(SessionProgress.create(first, textbook, 1, 5));
        em.persist(SessionProgress.create(second, textbook, 6, 7));
        cycle.settle(today.minusWeeks(1).atTime(20, 0));
        SettlementReport report = em.persist(SettlementReport.builder().tutoring(tutoring).cycle(cycle)
                .completedCount(2).targetCount(2).canceledCount(0).homeworkRate(100).understandingHigh(2).build());
        em.persist(SettlementReportProgress.create(report, textbook, "1강", "7강", 0));
        clearContext();

        // when: 2회차를 숙제 NOT_DONE · 이해도 LOW · 진도 6~9로 고친다
        UpdateRecordResponse response = tutoringRecordService.update(teacherId, second.getId(),
                new UpdateRecordRequest(List.of(new ProgressRequest(textbook.getId(), 6, 9)),
                        Understanding.LOW, HomeworkResult.NOT_DONE, null, null));
        clearContext();

        // then
        assertThat(response.reportRecalculated()).isTrue();
        SettlementReport recalculated = em.find(SettlementReport.class, report.getId());
        assertThat(recalculated.getHomeworkRate()).isEqualTo(50);
        assertThat(recalculated.getUnderstandingHigh()).isEqualTo(1);
        assertThat(recalculated.getUnderstandingLow()).isEqualTo(1);
        List<SettlementReportProgress> rows = em.getEntityManager()
                .createQuery("select p from SettlementReportProgress p where p.report.id = :id",
                        SettlementReportProgress.class)
                .setParameter("id", report.getId())
                .getResultList();
        assertThat(rows).extracting(SettlementReportProgress::getStartLabel, SettlementReportProgress::getEndLabel)
                .containsExactly(tuple("1강", "9강"));
    }

    private SaveRecordRequest sessionRequest(Long sessionId) {
        return new SaveRecordRequest(sessionId, null, null, null,
                List.of(new ProgressRequest(textbook.getId(), 6, 7)),
                Understanding.HIGH, HomeworkResult.DONE, "7강 예습", null);
    }

    private long countSessions() {
        return em.getEntityManager()
                .createQuery("select count(s) from Session s where s.tutoring.id = :id", Long.class)
                .setParameter("id", tutoring.getId())
                .getSingleResult();
    }

    // 1차 캐시 없이 서비스가 DB에서 다시 읽게 한다.
    private void clearContext() {
        em.flush();
        em.clear();
    }
}
