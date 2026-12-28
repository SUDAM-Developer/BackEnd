package com.sudam.domain.user.repository;

import com.sudam.domain.cycle.entity.Cycle;
import com.sudam.domain.participant.entity.Participant;
import com.sudam.domain.participant.enums.ParticipantLabel;
import com.sudam.domain.participant.repository.ParticipantRepository;
import com.sudam.domain.record.entity.SessionProgress;
import com.sudam.domain.record.entity.SessionRecord;
import com.sudam.domain.record.enums.Understanding;
import com.sudam.domain.record.repository.SessionProgressRepository;
import com.sudam.domain.record.repository.SessionRecordRepository;
import com.sudam.domain.report.entity.SettlementReport;
import com.sudam.domain.report.entity.SoftenedSentence;
import com.sudam.domain.report.repository.SettlementReportRepository;
import com.sudam.domain.schedule.entity.TeacherEvent;
import com.sudam.domain.schedule.enums.EventCategory;
import com.sudam.domain.schedule.repository.TeacherEventRepository;
import com.sudam.domain.session.entity.Session;
import com.sudam.domain.tutoring.entity.Textbook;
import com.sudam.domain.tutoring.entity.Tutoring;
import com.sudam.domain.tutoring.entity.TutoringSchedule;
import com.sudam.domain.tutoring.enums.ProgressUnit;
import com.sudam.domain.tutoring.repository.TutoringRepository;
import com.sudam.domain.user.entity.TeacherProfile;
import com.sudam.domain.user.entity.User;
import com.sudam.domain.user.enums.Provider;
import com.sudam.domain.user.enums.Subject;
import com.sudam.global.config.JpaConfig;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;
import org.springframework.context.annotation.Import;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 회원 탈퇴 파기 쿼리(#174)를 실제 MySQL로 확인한다: 탈퇴한 선생님의 기록 · 진도는 지워지고 코멘트 · 일정 메모는 비며,
 * 다른 선생님 데이터와 FK로 묶인 회차 · 리포트 행은 남는다. 롤백되어 데이터를 남기지 않는다.
 */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import(JpaConfig.class)
@DisplayName("회원 탈퇴 과외 데이터 파기 쿼리 (MySQL)")
class WithdrawalPurgeRepositoryTest {

    private static final LocalDate DAY = LocalDate.of(2026, 12, 9);
    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 18, 21, 0);

    @Autowired private TestEntityManager em;
    @Autowired private ParticipantRepository participantRepository;
    @Autowired private TutoringRepository tutoringRepository;
    @Autowired private SessionRecordRepository sessionRecordRepository;
    @Autowired private SessionProgressRepository sessionProgressRepository;
    @Autowired private SettlementReportRepository settlementReportRepository;
    @Autowired private TeacherEventRepository teacherEventRepository;

    @Test
    @DisplayName("탈퇴한 선생님의 기록 · 진도를 지우고 코멘트 · 일정 메모를 비우며, 다른 선생님 데이터는 그대로 둔다")
    void 파기_쿼리() {
        // given
        Seed withdrawing = seed("withdraw-it-a");
        Seed other = seed("withdraw-it-b");
        em.flush();
        em.clear();
        Long teacherId = withdrawing.teacher().getId();

        // when
        List<Long> participantIds = participantRepository.findActiveIdsByTeacherId(teacherId);
        sessionProgressRepository.deleteAllByTeacherId(teacherId);
        sessionRecordRepository.deleteAllByTeacherId(teacherId);
        settlementReportRepository.clearCommentsByTeacherId(teacherId);
        teacherEventRepository.deleteAllByTeacherId(teacherId, NOW);

        // then
        assertThat(participantIds).containsExactly(withdrawing.parent().getId());
        assertThat(tutoringRepository.findAllByTeacherIdAndDeletedAtIsNull(teacherId))
                .extracting(Tutoring::getId).containsExactly(withdrawing.tutoring().getId());

        assertThat(sessionRecordRepository.findById(withdrawing.record().getId())).isEmpty();
        assertThat(sessionProgressRepository.findById(withdrawing.progress().getId())).isEmpty();
        assertThat(em.find(Session.class, withdrawing.session().getId())).isNotNull();
        SettlementReport report = settlementReportRepository.findById(withdrawing.report().getId()).orElseThrow();
        assertThat(report.getComment()).isNull();
        assertThat(report.getAiDraftComment()).isNull();
        assertThat(report.getAiSoftenedSentences()).isNull();
        TeacherEvent event = teacherEventRepository.findById(withdrawing.event().getId()).orElseThrow();
        assertThat(event.getMemo()).isNull();
        assertThat(event.getDeletedAt()).isEqualTo(NOW);

        assertThat(sessionRecordRepository.findById(other.record().getId())).isPresent();
        assertThat(sessionProgressRepository.findById(other.progress().getId())).isPresent();
        assertThat(settlementReportRepository.findById(other.report().getId()).orElseThrow().getComment())
                .isEqualTo("서아가 이번 달 많이 늘었어요.");
        assertThat(teacherEventRepository.findById(other.event().getId()).orElseThrow().getMemo())
                .isEqualTo("서아 생일");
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
        Participant parent = em.persist(Participant.createParent(tutoring, ParticipantLabel.MOTHER, "01011112222"));
        Participant removed = Participant.createParent(tutoring, ParticipantLabel.FATHER, "01033334444");
        removed.remove(NOW.minusDays(3));
        em.persist(removed);
        Textbook textbook = em.persist(Textbook.builder().tutoring(tutoring).name("능률 VOCA")
                .progressUnit(ProgressUnit.PAGE).startPosition(1).build());
        Session session = em.persist(Session.completeRegular(tutoring, cycle, schedule, DAY));
        SessionRecord record = em.persist(SessionRecord.create(session, Understanding.HIGH, null,
                "단어 20개 외우기", "집중력이 좋아졌어요"));
        SessionProgress progress = em.persist(SessionProgress.create(session, textbook, 1, 10));
        SettlementReport report = SettlementReport.builder().tutoring(tutoring).cycle(cycle).completedCount(8)
                .targetCount(8).canceledCount(0).understandingHigh(8).build();
        report.applyAiDraft("서아가 이번 달 많이 늘었어요.",
                List.of(new SoftenedSentence("단어를 자꾸 까먹음", "서아가 이번 달 많이 늘었어요.")), NOW);
        em.persist(report);
        TeacherEvent event = em.persist(TeacherEvent.create(teacher, tutoring, EventCategory.BIRTHDAY, null,
                DAY.plusDays(5), "서아 생일", false));
        return new Seed(teacher, tutoring, parent, session, record, progress, report, event);
    }

    private record Seed(TeacherProfile teacher, Tutoring tutoring, Participant parent, Session session,
                        SessionRecord record, SessionProgress progress, SettlementReport report, TeacherEvent event) {
    }
}
