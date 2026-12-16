package com.sudam.domain.intro.repository;

import com.sudam.domain.intro.IntroFixtures;
import com.sudam.domain.intro.entity.TeacherIntro;
import com.sudam.domain.intro.enums.IntroAiStatus;
import com.sudam.domain.intro.enums.IntroCurrentStatus;
import com.sudam.domain.intro.enums.IntroExperience;
import com.sudam.domain.intro.enums.IntroSectionKey;
import com.sudam.domain.intro.enums.IntroStrength;
import com.sudam.domain.intro.service.IntroFillRule;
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
import org.springframework.dao.DataIntegrityViolationException;

import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;
import java.util.function.Function;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 소개서를 실제 MySQL로 확인한다: 입력 JSON 왕복, 칸 순서, 선생님당 1개, 진단 여부, 탈퇴 삭제.
 * 각 테스트는 롤백되어 데이터를 남기지 않는다.
 */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import(JpaConfig.class)
@DisplayName("TeacherIntroRepository 소개서 (MySQL)")
class TeacherIntroRepositoryTest {

    @Autowired private TestEntityManager em;
    @Autowired private TeacherIntroRepository repository;

    private TeacherProfile teacher;

    @BeforeEach
    void setUp() {
        User user = em.persist(User.createTeacher(Provider.KAKAO, "teacher-intro-it", "teacher-intro@sudam.app"));
        teacher = em.persist(TeacherProfile.create(user, "한서윤", List.of(Subject.ENGLISH), null));
        em.flush();
    }

    @Test
    @DisplayName("입력 JSON과 칸을 저장하고 다시 읽으면 칩 코드 · 기타 입력 · 칸 순서가 그대로다")
    void 왕복() {
        // given
        repository.save(IntroFixtures.diagnosed(teacher, IntroSectionKey.GUIDE, IntroSectionKey.CARE,
                IntroSectionKey.HEADLINE));
        em.flush();
        em.clear();

        // when
        TeacherIntro found = repository.findByTeacherId(teacher.getId()).orElseThrow();

        // then
        assertThat(found.getInputs().currentStatus().code()).isEqualTo(IntroCurrentStatus.ENROLLED);
        assertThat(found.getInputs().experience().code()).isEqualTo(IntroExperience.OTHER);
        assertThat(found.getInputs().experience().other()).isEqualTo("교회 학생부 교사");
        assertThat(found.getInputs().strengths()).extracting(choice -> choice.code())
                .containsExactly(IntroStrength.EXAM_ANALYSIS, IntroStrength.OTHER);
        assertThat(found.getSections()).extracting(section -> section.getSectionKey())
                .containsExactly(IntroSectionKey.HEADLINE, IntroSectionKey.CARE, IntroSectionKey.GUIDE);
        assertThat(found.getSections().get(0).isAiDraft()).isTrue();
    }

    @Test
    @DisplayName("선생님당 소개서는 1개다")
    void 선생님당_1개() {
        // given
        repository.saveAndFlush(IntroFixtures.intro(teacher));

        // when & then
        assertThatThrownBy(() -> repository.saveAndFlush(IntroFixtures.intro(teacher)))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    @DisplayName("입력만 저장한 소개서는 진단 전이고, 진단 시각이 있으면 진단한 것이다")
    void 진단_여부() {
        // given
        User other = em.persist(User.createTeacher(Provider.KAKAO, "teacher-intro-it-2", "teacher-intro2@sudam.app"));
        TeacherProfile otherTeacher = em.persist(TeacherProfile.create(other, "김하늘", List.of(Subject.MATH), null));
        repository.save(IntroFixtures.intro(teacher));
        repository.save(IntroFixtures.diagnosed(otherTeacher, IntroSectionKey.CARE));
        em.flush();

        // when & then
        assertThat(repository.existsByTeacherIdAndDiagnosedAtIsNotNull(teacher.getId())).isFalse();
        assertThat(repository.existsByTeacherIdAndDiagnosedAtIsNotNull(otherTeacher.getId())).isTrue();
    }

    @Test
    @DisplayName("탈퇴 삭제는 칸을 먼저 지우고 소개서를 지운다")
    void 탈퇴_삭제() {
        // given
        repository.save(IntroFixtures.diagnosedAll(teacher));
        em.flush();

        // when
        int sections = repository.deleteSectionsByTeacherId(teacher.getId());
        int intros = repository.deleteByTeacherId(teacher.getId());

        // then
        assertThat(sections).isEqualTo(8);
        assertThat(intros).isEqualTo(1);
        assertThat(repository.findByTeacherId(teacher.getId())).isEmpty();
    }

    @Test
    @DisplayName("잠그고 읽은 소개서를 다시 만들면 있던 칸을 덮어써서 UNIQUE(intro_id, section_key)에 걸리지 않는다")
    void 다시_만들기_덮어쓰기() {
        // given
        repository.save(IntroFixtures.diagnosedAll(teacher));
        em.flush();
        em.clear();
        TeacherIntro locked = repository.findByTeacherIdForUpdate(teacher.getId()).orElseThrow();
        locked.startGeneration();

        // when
        locked.completeGeneration(Arrays.stream(IntroSectionKey.values())
                        .collect(Collectors.toMap(Function.identity(), key -> key.name() + " 새 본문")),
                IntroFillRule.of(null), LocalDateTime.of(2026, 12, 16, 15, 0));
        em.flush();
        em.clear();

        // then
        TeacherIntro found = repository.findByTeacherId(teacher.getId()).orElseThrow();
        assertThat(found.getAiStatus()).isEqualTo(IntroAiStatus.DONE);
        assertThat(found.getSections()).hasSize(8)
                .allMatch(section -> section.getBody().equals(section.getSectionKey().name() + " 새 본문"));
    }
}
