package com.sudam.global.seed;

import com.sudam.domain.consult.entity.ConsultStudent;
import com.sudam.domain.curriculum.CurriculumFixtures;
import com.sudam.domain.curriculum.entity.Curriculum;
import com.sudam.domain.tutoring.entity.Tutoring;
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

import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 시드 리셋이 커리큘럼 · 상담 학생의 FK에 걸리지 않는지 실제 MySQL로 확인한다. 롤백되어 데이터를 남기지 않는다.
 */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import(JpaConfig.class)
@DisplayName("DemoSeedResetter 과외 삭제 (MySQL)")
class DemoSeedResetterRepositoryTest {

    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 24, 15, 0);

    @Autowired private TestEntityManager em;

    @Test
    @DisplayName("커리큘럼을 연결한 과외 · 받는 중인 과외도 지워지고, 커리큘럼 · 상담 학생은 참조만 비워진 채 남는다")
    void 커리큘럼이_있는_과외_삭제() {
        // given
        TeacherProfile teacher = em.persist(TeacherProfile.create(
                em.persist(User.createTeacher(Provider.KAKAO, "seed-reset-it", "seed-reset@sudam.app")),
                "한서윤", List.of(Subject.MATH), null));
        Tutoring linkedTutoring = em.persist(CurriculumFixtures.tutoring(teacher));
        Tutoring waitingTutoring = em.persist(CurriculumFixtures.tutoring(teacher));
        ConsultStudent linked = em.persist(ConsultStudent.createFor(teacher, CurriculumFixtures.values(null),
                linkedTutoring));
        linked.linkTutoring(linkedTutoring);
        Curriculum curriculum = em.persist(Curriculum.startFor(teacher, linked, CurriculumFixtures.plan()));
        curriculum.linkTutoring(linkedTutoring, NOW);
        ConsultStudent waiting = em.persist(ConsultStudent.createFor(teacher, CurriculumFixtures.values(null),
                waitingTutoring));
        em.flush();
        em.clear();

        // when
        int deleted = new DemoSeedResetter(em.getEntityManager()).deleteTutoringsOf(teacher.getId());
        em.clear();

        // then
        assertThat(deleted).isEqualTo(2);
        assertThat(em.find(Tutoring.class, linkedTutoring.getId())).isNull();
        assertThat(em.find(Curriculum.class, curriculum.getId()).getTutoring()).isNull();
        assertThat(em.find(ConsultStudent.class, linked.getId()).getTutoring()).isNull();
        assertThat(em.find(ConsultStudent.class, waiting.getId()).getTargetTutoring()).isNull();
    }
}
