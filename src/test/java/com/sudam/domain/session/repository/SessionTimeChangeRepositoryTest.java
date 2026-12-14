package com.sudam.domain.session.repository;

import com.sudam.domain.session.entity.Session;
import com.sudam.domain.session.entity.SessionTimeChange;
import com.sudam.domain.session.enums.SessionStatus;
import com.sudam.domain.session.enums.SessionType;
import com.sudam.domain.session.enums.TimeChangeStatus;
import com.sudam.domain.session.service.LessonSlot;
import com.sudam.domain.tutoring.entity.Tutoring;
import com.sudam.domain.tutoring.entity.TutoringSchedule;
import com.sudam.domain.user.entity.TeacherProfile;
import com.sudam.domain.user.entity.User;
import com.sudam.domain.user.enums.Provider;
import com.sudam.domain.user.enums.Subject;
import com.sudam.global.config.JpaConfig;
import org.junit.jupiter.api.BeforeEach;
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
 * 수업 시간 바꾸기를 실제 MySQL로 확인한다: V9 매핑, 기간 · 상태 조회, 시간을 바꾼 정규 회차 행.
 * 각 테스트는 롤백되어 데이터를 남기지 않는다.
 */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import(JpaConfig.class)
@DisplayName("SessionTimeChangeRepository 수업 시간 바꾸기 (MySQL)")
class SessionTimeChangeRepositoryTest {

    private static final LocalDate DATE = LocalDate.of(2026, 12, 16);
    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 14, 15, 0);

    @Autowired private TestEntityManager em;
    @Autowired private SessionTimeChangeRepository repository;
    @Autowired private SessionRepository sessionRepository;

    private Tutoring tutoring;
    private TutoringSchedule schedule;

    @BeforeEach
    void setUp() {
        User user = em.persist(User.createTeacher(Provider.KAKAO, "time-change-it", "time-change@sudam.app"));
        TeacherProfile teacher = em.persist(TeacherProfile.create(user, "한서윤", List.of(Subject.ENGLISH), null));
        tutoring = em.persist(Tutoring.builder().teacher(teacher).subjects(List.of(Subject.ENGLISH))
                .studentName("윤서아").gradeLevel(8).gradeSchoolYear(2026).build());
        schedule = em.persist(TutoringSchedule.builder().tutoring(tutoring).dayOfWeek(3).startTime(LocalTime.of(18, 0))
                .endTime(LocalTime.of(19, 30)).effectiveFrom(DATE.minusMonths(1)).build());
        em.flush();
    }

    private LessonSlot planned() {
        return new LessonSlot(tutoring.getId(), null, schedule.getId(), DATE, DATE, LocalTime.of(18, 0),
                LocalTime.of(19, 30), SessionType.REGULAR, SessionStatus.SCHEDULED, null, null, false);
    }

    @Test
    @DisplayName("과외 · 상태 · 기간으로 요청을 찾고, 같은 회차인지 알아본다")
    void 기간_상태_조회() {
        // given
        SessionTimeChange requested = repository.save(SessionTimeChange.request(tutoring, planned(), schedule, null,
                LocalTime.of(19, 0), LocalTime.of(20, 30)));
        SessionTimeChange canceled = repository.save(SessionTimeChange.request(tutoring, planned(), schedule, null,
                LocalTime.of(20, 0), LocalTime.of(21, 30)));
        canceled.cancel();
        em.flush();
        em.clear();

        // when
        List<SessionTimeChange> found = repository.findByStatusIn(List.of(tutoring.getId()),
                TimeChangeStatus.REQUESTED, DATE, DATE);

        // then
        assertThat(found).extracting(SessionTimeChange::getId).containsExactly(requested.getId());
        assertThat(found.getFirst().isFor(planned())).isTrue();
        assertThat(repository.findWithTutoringById(requested.getId())).get()
                .satisfies(change -> assertThat(change.getTutoring().getTeacher().getName()).isEqualTo("한서윤"));
    }

    @Test
    @DisplayName("시간을 바꾼 정규 회차 행은 (반복 일정, 원래 날짜)로 다시 찾히고 바뀐 시각 · 시간 변경 시각을 담는다")
    void 시간을_바꾼_정규_회차() {
        // given
        sessionRepository.save(Session.scheduleTimeChangedRegular(tutoring, schedule, DATE, LocalTime.of(19, 0),
                LocalTime.of(20, 30), NOW));
        em.flush();
        em.clear();

        // when
        Session found = sessionRepository.findByScheduleIdAndOriginalDate(schedule.getId(), DATE).orElseThrow();

        // then
        assertThat(found.getStatus()).isEqualTo(SessionStatus.SCHEDULED);
        assertThat(found.getStartTime()).isEqualTo(LocalTime.of(19, 0));
        assertThat(found.getTimeChangedAt()).isEqualTo(NOW);
    }
}
