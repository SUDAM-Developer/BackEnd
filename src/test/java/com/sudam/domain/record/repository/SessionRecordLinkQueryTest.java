package com.sudam.domain.record.repository;

import com.sudam.domain.cycle.entity.Cycle;
import com.sudam.domain.record.entity.SessionProgress;
import com.sudam.domain.record.entity.SessionRecord;
import com.sudam.domain.record.enums.Understanding;
import com.sudam.domain.session.entity.Session;
import com.sudam.domain.tutoring.entity.Textbook;
import com.sudam.domain.tutoring.entity.Tutoring;
import com.sudam.domain.tutoring.enums.ProgressUnit;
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
import org.springframework.data.domain.Limit;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 학부모 수업 근황 · 다음 숙제 링크가 쓰는 두 조회를 실제 MySQL로 확인한다. 정렬 · 개수 제한 · 기준 날짜 경계를 본다.
 * 각 테스트는 롤백되어 데이터를 남기지 않는다.
 */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import(JpaConfig.class)
@DisplayName("수업 근황 링크 조회 쿼리 (MySQL)")
class SessionRecordLinkQueryTest {

    private static final LocalDate DATE = LocalDate.of(2026, 9, 30);

    @Autowired private TestEntityManager em;
    @Autowired private SessionRecordRepository sessionRecordRepository;
    @Autowired private SessionProgressRepository sessionProgressRepository;

    private Tutoring tutoring;
    private Cycle cycle;

    @BeforeEach
    void setUp() {
        User user = em.persist(User.createTeacher(Provider.KAKAO, "lesson-update-it", "lesson-update@sudam.app"));
        TeacherProfile teacher = em.persist(TeacherProfile.create(user, "한서윤", List.of(Subject.ENGLISH), null));
        tutoring = em.persist(Tutoring.builder().teacher(teacher).subjects(List.of(Subject.ENGLISH))
                .studentName("윤서아").gradeLevel(9).gradeSchoolYear(2026).build());
        cycle = em.persist(Cycle.open(tutoring, 1, LocalDateTime.of(2026, 9, 1, 9, 0)));
    }

    @Test
    @DisplayName("기준 날짜보다 앞선 기록만 최근 회차부터 limit개 가져온다 (같은 날 · 뒤 날짜 제외)")
    void 지난_근황은_앞선_날짜_최근순_3개() {
        // given
        for (int daysBefore : List.of(8, 6, 4, 2, 0, -2)) {
            recordOn(DATE.minusDays(daysBefore));
        }
        em.flush();
        em.clear();

        // when
        List<SessionRecord> recent = sessionRecordRepository.findRecentBefore(tutoring.getId(), DATE, Limit.of(3));

        // then
        assertThat(recent).extracting(record -> record.getSession().getSessionDate())
                .containsExactly(DATE.minusDays(2), DATE.minusDays(4), DATE.minusDays(6));
    }

    @Test
    @DisplayName("여러 회차의 진도를 교재와 함께 한 번에, 교재 ID 순으로 가져온다")
    void 여러_회차_진도를_교재와_함께() {
        // given
        Textbook first = em.persist(Textbook.builder().tutoring(tutoring).name("수능특강")
                .progressUnit(ProgressUnit.CUSTOM).customUnitLabel("강").build());
        Textbook second = em.persist(Textbook.builder().tutoring(tutoring).name("Grammar Zone")
                .progressUnit(ProgressUnit.UNIT).build());
        Session today = recordOn(DATE).getSession();
        Session previous = recordOn(DATE.minusDays(2)).getSession();
        em.persist(SessionProgress.create(today, second, 16, 17));
        em.persist(SessionProgress.create(today, first, 5, 5));
        em.persist(SessionProgress.create(previous, first, 4, 4));
        em.flush();
        em.clear();

        // when
        List<SessionProgress> progress = sessionProgressRepository
                .findAllWithTextbookBySessionIdIn(List.of(today.getId(), previous.getId()));

        // then
        assertThat(progress).hasSize(3);
        assertThat(progress).extracting(row -> row.getTextbook().getName())
                .containsExactly("수능특강", "수능특강", "Grammar Zone");
    }

    private SessionRecord recordOn(LocalDate date) {
        Session session = em.persist(Session.completeExtra(tutoring, cycle, date));
        return em.persist(SessionRecord.create(session, Understanding.HIGH, null, "7강 예습", null));
    }
}
