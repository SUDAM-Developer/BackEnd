package com.sudam.domain.user.repository;

import com.sudam.domain.cycle.entity.Cycle;
import com.sudam.domain.participant.entity.Participant;
import com.sudam.domain.participant.enums.ParticipantLabel;
import com.sudam.domain.record.entity.SessionProgress;
import com.sudam.domain.record.entity.SessionRecord;
import com.sudam.domain.record.enums.Understanding;
import com.sudam.domain.report.entity.SettlementReport;
import com.sudam.domain.report.entity.SoftenedSentence;
import com.sudam.domain.schedule.entity.CalendarSubscription;
import com.sudam.domain.schedule.entity.TeacherEvent;
import com.sudam.domain.schedule.enums.EventCategory;
import com.sudam.domain.session.entity.Session;
import com.sudam.domain.tutoring.entity.Textbook;
import com.sudam.domain.tutoring.entity.Tutoring;
import com.sudam.domain.tutoring.entity.TutoringSchedule;
import com.sudam.domain.tutoring.enums.ProgressUnit;
import com.sudam.domain.user.entity.TeacherProfile;
import com.sudam.domain.user.entity.User;
import com.sudam.domain.user.enums.Provider;
import com.sudam.domain.user.enums.Subject;
import com.sudam.global.config.JpaConfig;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;
import org.springframework.context.annotation.Import;
import org.springframework.core.io.ClassPathResource;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * V15(이전에 탈퇴한 선생님 데이터 정리) SQL을 실제 MySQL에서 실행해 확인한다. 롤백되어 데이터를 남기지 않는다.
 *
 * <p>Flyway 대상 버전을 14로 묶어 로컬 DB에 V15를 적용하지 않고, 같은 SQL 파일을 테스트 트랜잭션 안에서 직접 실행한다.
 * V15가 V13(리포트 AI 초안 열)을 비우므로 대상은 V13 · V14가 들어간 14다.
 */
@DataJpaTest(properties = "spring.flyway.target=14")
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import(JpaConfig.class)
@DisplayName("V15 탈퇴 선생님 데이터 정리 SQL (MySQL)")
class WithdrawnTeacherDataMigrationTest {

    private static final String MIGRATION = "db/migration/V15__purge_withdrawn_teacher_data.sql";
    private static final LocalDate DAY = LocalDate.of(2026, 12, 9);
    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 18, 21, 0);

    @Autowired private TestEntityManager em;

    @Test
    @DisplayName("탈퇴한 선생님만 기록 · 진도 삭제, 코멘트 · 일정 메모 · 연락처 · 링크 · 학생 이름 파기, 구독 폐기하고 두 번 돌려도 같다")
    void 탈퇴_선생님_정리() throws IOException {
        // given
        Seed withdrawn = seed("v15-it-withdrawn");
        withdrawn.teacher().getUser().withdraw();
        Seed active = seed("v15-it-active");
        em.flush();
        em.clear();

        // when: 이미 정리된 행에 다시 돌아도 안전한지 두 번 실행한다
        runMigration();
        runMigration();
        em.clear();

        // then: 탈퇴한 선생님
        assertThat(em.find(SessionRecord.class, withdrawn.record().getId())).isNull();
        assertThat(em.find(SessionProgress.class, withdrawn.progress().getId())).isNull();
        assertThat(em.find(Session.class, withdrawn.session().getId())).isNotNull();
        SettlementReport withdrawnReport = em.find(SettlementReport.class, withdrawn.report().getId());
        assertThat(withdrawnReport.getComment()).isNull();
        assertThat(withdrawnReport.getAiDraftComment()).isNull();
        assertThat(withdrawnReport.getAiSoftenedSentences()).isNull();
        TeacherEvent event = em.find(TeacherEvent.class, withdrawn.event().getId());
        assertThat(event.getMemo()).isNull();
        assertThat(event.isDeleted()).isTrue();
        Participant parent = em.find(Participant.class, withdrawn.parent().getId());
        assertThat(parent.getPhone()).isNull();
        assertThat(parent.getLinkToken()).isNull();
        assertThat(parent.getRemovedAt()).isNotNull();
        assertThat(em.find(CalendarSubscription.class, withdrawn.subscription().getId()).isRevoked()).isTrue();
        Tutoring tutoring = em.find(Tutoring.class, withdrawn.tutoring().getId());
        assertThat(tutoring.getStudentName()).isNull();
        assertThat(tutoring.isDeleted()).isTrue();

        // then: 탈퇴하지 않은 선생님은 그대로
        assertThat(em.find(SessionRecord.class, active.record().getId())).isNotNull();
        assertThat(em.find(SessionProgress.class, active.progress().getId())).isNotNull();
        assertThat(em.find(SettlementReport.class, active.report().getId()).getComment()).isEqualTo("서아가 늘었어요.");
        assertThat(em.find(TeacherEvent.class, active.event().getId()).getMemo()).isEqualTo("서아 생일");
        Participant activeParent = em.find(Participant.class, active.parent().getId());
        assertThat(activeParent.getPhone()).isEqualTo("01011112222");
        assertThat(activeParent.getRemovedAt()).isNull();
        assertThat(em.find(CalendarSubscription.class, active.subscription().getId()).isRevoked()).isFalse();
        assertThat(em.find(Tutoring.class, active.tutoring().getId()).getStudentName()).isEqualTo("윤서아");
    }

    // 주석 줄을 빼고 ';'로 나눠 문장마다 실행한다 (V15에는 문자열 안 ';'이 없다).
    private void runMigration() throws IOException {
        String sql = new ClassPathResource(MIGRATION).getContentAsString(StandardCharsets.UTF_8);
        String body = sql.lines().filter(line -> !line.trim().startsWith("--")).collect(Collectors.joining("\n"));
        EntityManager entityManager = em.getEntityManager();
        Arrays.stream(body.split(";")).map(String::trim).filter(statement -> !statement.isEmpty())
                .forEach(statement -> entityManager.createNativeQuery(statement).executeUpdate());
    }

    private Seed seed(String providerId) {
        User user = em.persist(User.createTeacher(Provider.KAKAO, providerId, providerId + "@sudam.app"));
        TeacherProfile teacher = em.persist(TeacherProfile.create(user, "한서윤", List.of(Subject.ENGLISH), null));
        Tutoring tutoring = em.persist(Tutoring.builder().teacher(teacher).subjects(List.of(Subject.ENGLISH))
                .studentName("윤서아").gradeLevel(10).gradeSchoolYear(2026).build());
        TutoringSchedule schedule = em.persist(TutoringSchedule.builder().tutoring(tutoring).dayOfWeek(3)
                .startTime(LocalTime.of(18, 0)).endTime(LocalTime.of(19, 30)).effectiveFrom(DAY.minusMonths(2))
                .build());
        Cycle cycle = em.persist(Cycle.open(tutoring, 1, NOW.minusMonths(1)));
        Participant parent = Participant.createParent(tutoring, ParticipantLabel.MOTHER, "01011112222");
        parent.issueLinkToken(providerId + "-link", NOW.minusDays(20));
        em.persist(parent);
        CalendarSubscription subscription = em.persist(
                CalendarSubscription.forParticipant(parent, providerId + "-cal", NOW.minusDays(10)));
        Textbook textbook = em.persist(Textbook.builder().tutoring(tutoring).name("능률 VOCA")
                .progressUnit(ProgressUnit.PAGE).startPosition(1).build());
        Session session = em.persist(Session.completeRegular(tutoring, cycle, schedule, DAY));
        SessionRecord record = em.persist(SessionRecord.create(session, Understanding.HIGH, null,
                "단어 20개 외우기", "집중력이 좋아졌어요"));
        SessionProgress progress = em.persist(SessionProgress.create(session, textbook, 1, 10));
        SettlementReport report = SettlementReport.builder().tutoring(tutoring).cycle(cycle).completedCount(8)
                .targetCount(8).canceledCount(0).understandingHigh(8).build();
        report.applyAiDraft("서아가 늘었어요.", List.of(new SoftenedSentence("단어를 자꾸 까먹음", "서아가 늘었어요.")), NOW);
        em.persist(report);
        TeacherEvent event = em.persist(TeacherEvent.create(teacher, tutoring, EventCategory.BIRTHDAY, null,
                DAY.plusDays(5), "서아 생일", false));
        return new Seed(teacher, tutoring, parent, subscription, session, record, progress, report, event);
    }

    private record Seed(TeacherProfile teacher, Tutoring tutoring, Participant parent,
                        CalendarSubscription subscription, Session session, SessionRecord record,
                        SessionProgress progress, SettlementReport report, TeacherEvent event) {
    }
}
