package com.sudam.domain.intro.repository;

import com.sudam.domain.intro.dto.IntroChoice;
import com.sudam.domain.intro.dto.IntroDraftInputs;
import com.sudam.domain.intro.entity.TeacherIntroInputDraft;
import com.sudam.domain.intro.enums.IntroExperience;
import com.sudam.domain.intro.enums.IntroStrength;
import com.sudam.domain.intro.enums.IntroTargetLevel;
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

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 소개서 임시 저장을 실제 MySQL로 확인한다: 빈 칸이 섞인 입력 JSON 왕복, 덮어쓰기, 선생님당 1개, 탈퇴 삭제.
 * 각 테스트는 롤백되어 데이터를 남기지 않는다.
 */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import(JpaConfig.class)
@DisplayName("TeacherIntroInputDraftRepository 소개서 임시 저장 (MySQL)")
class TeacherIntroInputDraftRepositoryTest {

    private static final IntroDraftInputs PARTIAL = new IntroDraftInputs("이화여대", null, null, null,
            new IntroChoice<>(IntroExperience.OTHER, null),
            List.of(new IntroChoice<>(IntroStrength.GRADES, null)), null, null);

    @Autowired private TestEntityManager em;
    @Autowired private TeacherIntroInputDraftRepository repository;

    private TeacherProfile teacher;

    @BeforeEach
    void setUp() {
        User user = em.persist(User.createTeacher(Provider.KAKAO, "intro-draft-it", "intro-draft@sudam.app"));
        teacher = em.persist(TeacherProfile.create(user, "한서윤", List.of(Subject.ENGLISH), null));
        em.flush();
    }

    @Test
    @DisplayName("빈 칸이 있는 입력을 저장하고 다시 읽으면 그대로다")
    void 왕복() {
        // given
        repository.save(TeacherIntroInputDraft.create(teacher, PARTIAL));
        em.flush();
        em.clear();

        // when
        TeacherIntroInputDraft found = repository.findByTeacherId(teacher.getId()).orElseThrow();

        // then
        assertThat(found.getInputs()).isEqualTo(PARTIAL);
    }

    @Test
    @DisplayName("여러 개 고르기 전에 저장한 단일 값(targetLevel · fitStudent)은 하나짜리 목록으로 읽는다")
    void 옛_입력_읽기() {
        // given
        TeacherIntroInputDraft draft = repository.saveAndFlush(TeacherIntroInputDraft.create(teacher, PARTIAL));
        em.getEntityManager().createNativeQuery("UPDATE teacher_intro_input_drafts SET inputs = :inputs WHERE id = :id")
                .setParameter("inputs", """
                        {"schoolMajor": "연세대", "currentStatus": null, "targetLevel": {"code": "HIGH", "other": null},
                         "fitStudent": null, "experience": null, "strengths": [], "style": null, "achievementLine": null}
                        """)
                .setParameter("id", draft.getId())
                .executeUpdate();
        em.clear();

        // when
        IntroDraftInputs found = repository.findByTeacherId(teacher.getId()).orElseThrow().getInputs();

        // then
        assertThat(found.targetLevels()).containsExactly(new IntroChoice<>(IntroTargetLevel.HIGH, null));
        assertThat(found.fitStudents()).isEmpty();
    }

    @Test
    @DisplayName("덮어쓴 입력이 DB에 반영된다")
    void 덮어쓰기() {
        // given
        TeacherIntroInputDraft draft = repository.saveAndFlush(TeacherIntroInputDraft.create(teacher, PARTIAL));
        IntroDraftInputs changed = new IntroDraftInputs("연세대", null, null, null, null, List.of(), null, "한 줄");

        // when
        draft.overwrite(changed);
        em.flush();
        em.clear();

        // then
        assertThat(repository.findByTeacherId(teacher.getId()).orElseThrow().getInputs()).isEqualTo(changed);
    }

    @Test
    @DisplayName("선생님당 임시 저장은 1개다")
    void 선생님당_1개() {
        // given
        repository.saveAndFlush(TeacherIntroInputDraft.create(teacher, PARTIAL));

        // when & then
        assertThatThrownBy(() -> repository.saveAndFlush(TeacherIntroInputDraft.create(teacher, PARTIAL)))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    @DisplayName("탈퇴 삭제는 그 선생님의 임시 저장만 지운다")
    void 탈퇴_삭제() {
        // given
        User other = em.persist(User.createTeacher(Provider.KAKAO, "intro-draft-it-2", "intro-draft2@sudam.app"));
        TeacherProfile otherTeacher = em.persist(TeacherProfile.create(other, "김하늘", List.of(Subject.MATH), null));
        repository.save(TeacherIntroInputDraft.create(teacher, PARTIAL));
        repository.save(TeacherIntroInputDraft.create(otherTeacher, PARTIAL));
        em.flush();

        // when
        int deleted = repository.deleteByTeacherId(teacher.getId());

        // then
        assertThat(deleted).isEqualTo(1);
        assertThat(repository.findByTeacherId(teacher.getId())).isEmpty();
        assertThat(repository.findByTeacherId(otherTeacher.getId())).isPresent();
    }
}
