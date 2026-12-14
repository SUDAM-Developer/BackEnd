package com.sudam.domain.user.repository;

import com.sudam.domain.user.entity.TeacherProfile;
import com.sudam.domain.user.entity.User;
import com.sudam.domain.user.enums.OnboardingStage;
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
 * 가입 단계 · 준비 카드 숨김 컬럼(V10)을 실제 MySQL로 확인한다. 롤백되어 데이터를 남기지 않는다.
 */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import(JpaConfig.class)
@DisplayName("TeacherProfile 가입 단계 · 준비 카드 (MySQL)")
class TeacherProfileOnboardingRepositoryTest {

    @Autowired private TestEntityManager em;
    @Autowired private TeacherProfileRepository repository;

    @Test
    @DisplayName("새 프로필은 단계가 비어 있고, 고른 단계와 카드 숨김 시각이 저장된다")
    void 단계_저장() {
        // given
        User user = em.persist(User.createTeacher(Provider.KAKAO, "onboarding-it", "onboarding@sudam.app"));
        TeacherProfile profile = em.persist(TeacherProfile.create(user, "한서윤", List.of(Subject.ENGLISH), null));
        em.flush();
        em.clear();
        assertThat(repository.findById(profile.getId()).orElseThrow().getOnboardingStage()).isNull();

        // when
        TeacherProfile found = repository.findById(profile.getId()).orElseThrow();
        found.chooseStage(OnboardingStage.PREPARING);
        found.hidePrepCard(LocalDateTime.of(2026, 12, 14, 15, 0));
        em.flush();
        em.clear();

        // then
        TeacherProfile reloaded = repository.findById(profile.getId()).orElseThrow();
        assertThat(reloaded.getOnboardingStage()).isEqualTo(OnboardingStage.PREPARING);
        assertThat(reloaded.isTabsLocked()).isTrue();
        assertThat(reloaded.isPrepCardHidden()).isTrue();
    }
}
