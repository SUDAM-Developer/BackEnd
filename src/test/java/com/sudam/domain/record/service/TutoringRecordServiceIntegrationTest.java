package com.sudam.domain.record.service;

import com.sudam.domain.cycle.entity.Cycle;
import com.sudam.domain.record.dto.request.SaveRecordRequest;
import com.sudam.domain.record.dto.request.SaveRecordRequest.ProgressRequest;
import com.sudam.domain.record.dto.response.SaveRecordResponse;
import com.sudam.domain.record.enums.HomeworkResult;
import com.sudam.domain.record.enums.Understanding;
import com.sudam.domain.record.exception.RecordException;
import com.sudam.domain.session.entity.Session;
import com.sudam.domain.session.enums.SessionStatus;
import com.sudam.domain.session.enums.SessionType;
import com.sudam.domain.session.service.LessonCalendar;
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
import java.time.LocalTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;

/**
 * 저장된 예정 회차(보강)를 기록하는 흐름을 실제 MySQL로 확인한다. 새 행 없이 그 행이 바뀌는지,
 * 인정 회차 조회(JPQL) 전 자동 flush로 바뀐 행이 순번 · 인정 수에 들어가는지, 정산 날짜 집계 쿼리로 막히는지를 본다.
 * 정산 자체는 이 테스트의 관심사가 아니라 SettlementService를 mock으로 둔다. 각 테스트는 롤백된다.
 */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import({JpaConfig.class, ClockConfig.class, LessonCalendar.class, RecordLessonFinder.class,
        TutoringRecordService.class})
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

    private SaveRecordRequest sessionRequest(Long sessionId) {
        return new SaveRecordRequest(sessionId, null, null,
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
