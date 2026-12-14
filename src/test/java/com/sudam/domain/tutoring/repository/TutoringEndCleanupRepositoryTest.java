package com.sudam.domain.tutoring.repository;

import com.sudam.domain.cycle.entity.Cycle;
import com.sudam.domain.makeup.entity.MakeupCandidate;
import com.sudam.domain.makeup.entity.MakeupRequest;
import com.sudam.domain.makeup.repository.MakeupRequestRepository;
import com.sudam.domain.participant.entity.Participant;
import com.sudam.domain.participant.enums.ParticipantLabel;
import com.sudam.domain.session.entity.Session;
import com.sudam.domain.session.entity.SessionTimeChange;
import com.sudam.domain.session.enums.CancelReason;
import com.sudam.domain.session.enums.SessionStatus;
import com.sudam.domain.session.enums.SessionType;
import com.sudam.domain.session.repository.SessionRepository;
import com.sudam.domain.session.repository.SessionTimeChangeRepository;
import com.sudam.domain.session.service.LessonSlot;
import com.sudam.domain.tutoring.entity.Tutoring;
import com.sudam.domain.tutoring.entity.TutoringSchedule;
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

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 수업 종료의 '앞으로의 수업 삭제'를 실제 MySQL로 확인한다: 시간 바꾸기 이력 → 보강 요청 → 예정 회차 순서면 FK에 걸리지 않고,
 * 기록 · 휴강한 회차는 남는다. 롤백되어 데이터를 남기지 않는다.
 */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import(JpaConfig.class)
@DisplayName("수업 종료 예정 회차 정리 (MySQL)")
class TutoringEndCleanupRepositoryTest {

    private static final LocalDate DAY = LocalDate.of(2026, 12, 16);
    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 14, 20, 0);

    @Autowired private TestEntityManager em;
    @Autowired private SessionRepository sessionRepository;
    @Autowired private SessionTimeChangeRepository timeChangeRepository;
    @Autowired private MakeupRequestRepository makeupRequestRepository;

    @Test
    @DisplayName("예정 회차(보강 · 시간을 바꾼 회차)와 그 이력 · 보강 요청을 지우고, 휴강 · 기록 회차는 남긴다")
    void 예정_회차_정리() {
        // given
        User user = em.persist(User.createTeacher(Provider.KAKAO, "tutoring-end-it", "tutoring-end@sudam.app"));
        TeacherProfile teacher = em.persist(TeacherProfile.create(user, "한서윤", List.of(Subject.ENGLISH), null));
        Tutoring tutoring = em.persist(Tutoring.builder().teacher(teacher).subjects(List.of(Subject.ENGLISH))
                .studentName("윤서아").gradeLevel(10).gradeSchoolYear(2026).build());
        TutoringSchedule schedule = em.persist(TutoringSchedule.builder().tutoring(tutoring).dayOfWeek(3)
                .startTime(LocalTime.of(18, 0)).endTime(LocalTime.of(19, 30)).effectiveFrom(DAY.minusMonths(2)).build());
        Cycle cycle = em.persist(Cycle.open(tutoring, 1, NOW.minusMonths(1)));
        Participant parent = em.persist(Participant.createParent(tutoring, ParticipantLabel.MOTHER, "01011112222"));

        // 휴강한 회차 → 학부모가 고른 보강 예정 회차 (SELECTED)
        Session canceled = em.persist(Session.cancelRegular(tutoring, null, schedule, DAY.minusDays(7),
                CancelReason.TEACHER, false, NOW.minusDays(8)));
        Session makeup = em.persist(Session.scheduleMakeup(tutoring, DAY.plusDays(2), LocalTime.of(17, 0),
                LocalTime.of(18, 30)));
        MakeupRequest request = MakeupRequest.send(canceled,
                List.of(MakeupCandidate.of(DAY.plusDays(2), LocalTime.of(17, 0), Duration.ofMinutes(90))),
                NOW.minusDays(8));
        request.select(parent, makeup, NOW.minusDays(7));
        em.persist(request);
        // 시간을 바꾼 정규 회차 + 반영된 시간 바꾸기 이력
        Session timeChanged = em.persist(Session.scheduleTimeChangedRegular(tutoring, schedule, DAY,
                LocalTime.of(19, 0), LocalTime.of(20, 30), NOW.minusDays(1)));
        LessonSlot slot = new LessonSlot(tutoring.getId(), null, schedule.getId(), DAY, DAY, LocalTime.of(18, 0),
                LocalTime.of(19, 30), SessionType.REGULAR, SessionStatus.SCHEDULED, null, null, false);
        SessionTimeChange change = SessionTimeChange.request(tutoring, slot, schedule, null, LocalTime.of(19, 0),
                LocalTime.of(20, 30));
        change.apply(timeChanged, NOW.minusDays(1));
        em.persist(change);
        // 기록한 회차
        Session recorded = em.persist(Session.completeRegular(tutoring, cycle, schedule, DAY.minusDays(14)));
        em.flush();
        em.clear();

        // when
        List<Long> scheduledIds = sessionRepository.findScheduledIds(tutoring.getId());
        timeChangeRepository.deleteAllBySessionIdIn(scheduledIds);
        makeupRequestRepository.deleteAllByMakeupSessionIdIn(scheduledIds);
        sessionRepository.deleteAllByIdIn(scheduledIds);

        // then
        assertThat(scheduledIds).containsExactlyInAnyOrder(makeup.getId(), timeChanged.getId());
        assertThat(sessionRepository.findById(makeup.getId())).isEmpty();
        assertThat(sessionRepository.findById(timeChanged.getId())).isEmpty();
        assertThat(timeChangeRepository.findById(change.getId())).isEmpty();
        assertThat(makeupRequestRepository.findById(request.getId())).isEmpty();
        assertThat(sessionRepository.findById(canceled.getId())).isPresent();
        assertThat(sessionRepository.findById(recorded.getId())).isPresent();
    }
}
