package com.sudam.domain.consult.repository;

import com.sudam.domain.consult.entity.ConsultStudent;
import com.sudam.domain.consult.enums.ConsultGoal;
import com.sudam.domain.consult.enums.CurrentLevel;
import com.sudam.domain.intro.dto.IntroChoice;
import com.sudam.domain.curriculum.CurriculumFixtures;
import com.sudam.domain.tutoring.entity.Tutoring;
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
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 상담 학생 정보를 실제 MySQL로 확인한다: V11 스키마와 엔티티 매핑, 마지막 상담 학생 조회, 탈퇴 삭제.
 * 각 테스트는 롤백되어 데이터를 남기지 않는다.
 */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import(JpaConfig.class)
@DisplayName("ConsultStudentRepository 상담 학생 정보 (MySQL)")
class ConsultStudentRepositoryTest {

    @Autowired private TestEntityManager em;
    @Autowired private ConsultStudentRepository repository;

    private TeacherProfile teacher;
    private TeacherProfile other;

    @BeforeEach
    void setUp() {
        teacher = em.persist(TeacherProfile.create(
                em.persist(User.createTeacher(Provider.KAKAO, "consult-it-1", "consult1@sudam.app")),
                "한서윤", List.of(Subject.ENGLISH), null));
        other = em.persist(TeacherProfile.create(
                em.persist(User.createTeacher(Provider.KAKAO, "consult-it-2", "consult2@sudam.app")),
                "김민준", List.of(Subject.MATH), null));
        em.flush();
    }

    @Test
    @DisplayName("저장한 값을 다시 읽으면 칩 · 기타 입력 · 계산값 · 상담 메모가 그대로다")
    void 저장_후_조회() {
        // given
        ConsultStudent saved = repository.saveAndFlush(ConsultStudent.create(teacher, ConsultStudent.Values.builder()
                .studentName("이도윤").gradeLevel(0).gradeOther("재수생").gradeSchoolYear(2026)
                .subject(Subject.OTHER).subjectOther("한국사")
                .currentLevel(CurrentLevel.UPPER_MIDDLE)
                .goals(List.of(new IntroChoice<>(ConsultGoal.SUNEUNG, null), new IntroChoice<>(ConsultGoal.OTHER, "내신 1등급")))
                .upcomingExam("12월 기말고사").periodLabel("10주").periodWeeks(10)
                .frequencyLabel("주 3회").lessonsPerWeek(3).consultMemo("가".repeat(2000)).build()));
        em.clear();

        // when
        ConsultStudent found = repository.findById(saved.getId()).orElseThrow();

        // then
        assertThat(found.getGradeOther()).isEqualTo("재수생");
        assertThat(found.getSubject()).isEqualTo(Subject.OTHER);
        assertThat(found.getCurrentLevel()).isEqualTo(CurrentLevel.UPPER_MIDDLE);
        assertThat(found.getGoals()).containsExactly(new IntroChoice<>(ConsultGoal.SUNEUNG, null),
                new IntroChoice<>(ConsultGoal.OTHER, "내신 1등급"));
        assertThat(found.getPeriodWeeks()).isEqualTo(10);
        assertThat(found.getConsultMemo()).hasSize(2000);
        assertThat(found.getCreatedAt()).isNotNull();
        assertThat(found.isReadOnly()).isFalse();
    }

    @Test
    @DisplayName("마지막 상담 학생은 지운 것을 빼고 그 선생님의 가장 최근 것이다")
    void 마지막_상담_학생() {
        // given
        ConsultStudent first = repository.save(ConsultStudent.create(teacher, values("첫째")));
        ConsultStudent deleted = repository.save(ConsultStudent.create(teacher, values("지움")));
        ReflectionTestUtils.setField(deleted, "deletedAt", LocalDateTime.of(2026, 12, 14, 15, 0));
        repository.save(ConsultStudent.create(other, values("남의 학생")));
        em.flush();

        // when & then
        assertThat(repository.findTopByTeacherIdAndDeletedAtIsNullOrderByIdDesc(teacher.getId()))
                .get().extracting(ConsultStudent::getId).isEqualTo(first.getId());
    }

    @Test
    @DisplayName("기존 과외용 상담 학생은 과외 하나에 여러 명일 수 있고, 지우거나 연결한 것을 뺀 가장 최근 것을 찾는다")
    void 기존_과외용_상담_학생() {
        // given
        Tutoring target = em.persist(CurriculumFixtures.tutoring(teacher));
        repository.save(ConsultStudent.create(teacher, values("새 학생")));
        ConsultStudent waiting = repository.save(ConsultStudent.createFor(teacher, values("입력 중"), target));
        ConsultStudent linked = repository.save(ConsultStudent.createFor(teacher, values("연결됨"), target));
        linked.linkTutoring(target);
        ConsultStudent deleted = repository.save(ConsultStudent.createFor(teacher, values("지움"), target));
        ReflectionTestUtils.setField(deleted, "deletedAt", LocalDateTime.of(2026, 12, 24, 15, 0));
        em.flush();
        em.clear();

        // when
        Optional<ConsultStudent> found = repository
                .findTopByTargetTutoringIdAndTutoringIsNullAndDeletedAtIsNullOrderByIdDesc(target.getId());

        // then
        assertThat(found).map(ConsultStudent::getId).contains(waiting.getId());
        assertThat(found.orElseThrow().activeTargetTutoringId()).isEqualTo(target.getId());
    }

    @Test
    @DisplayName("탈퇴 삭제는 그 선생님의 상담 학생만 지운다")
    void 탈퇴_삭제() {
        // given
        repository.save(ConsultStudent.create(teacher, values("이도윤")));
        repository.save(ConsultStudent.create(teacher, values("박지후")));
        ConsultStudent others = repository.save(ConsultStudent.create(other, values("남의 학생")));
        em.flush();

        // when
        int deleted = repository.deleteByTeacherId(teacher.getId());

        // then
        assertThat(deleted).isEqualTo(2);
        assertThat(repository.findAll()).extracting(ConsultStudent::getId).contains(others.getId())
                .hasSizeGreaterThanOrEqualTo(1);
        assertThat(repository.findTopByTeacherIdAndDeletedAtIsNullOrderByIdDesc(teacher.getId())).isEmpty();
    }

    private static ConsultStudent.Values values(String name) {
        return ConsultStudent.Values.builder()
                .studentName(name).gradeLevel(10).gradeSchoolYear(2026).subject(Subject.ENGLISH)
                .currentLevel(CurrentLevel.MIDDLE).goals(List.of(new IntroChoice<>(ConsultGoal.SCHOOL_EXAM, null)))
                .periodLabel("3개월").periodWeeks(12).frequencyLabel("주 2회").lessonsPerWeek(2).build();
    }
}
