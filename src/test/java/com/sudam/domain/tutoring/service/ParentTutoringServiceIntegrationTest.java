package com.sudam.domain.tutoring.service;

import com.sudam.domain.participant.entity.Participant;
import com.sudam.domain.participant.enums.NotificationConsent;
import com.sudam.domain.participant.enums.ParticipantLabel;
import com.sudam.domain.participant.service.ParticipantLinkService;
import com.sudam.domain.push.service.PushNotificationService;
import com.sudam.domain.session.service.LessonCalendar;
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
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verifyNoInteractions;

/**
 * 학부모 자녀 알림 동의를 실제 MySQL로 확인한다. 동의 저장이 학생 초대 수락(벌크 UPDATE)을 덮어쓰지 않는지 본다.
 * 각 테스트는 롤백되어 데이터를 남기지 않는다.
 */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import({JpaConfig.class, ParentTutoringService.class, ParticipantLinkService.class,
        ParentTutoringServiceIntegrationTest.FixedClockConfig.class})
@DisplayName("ParentTutoringService 자녀 알림 동의 (MySQL)")
class ParentTutoringServiceIntegrationTest {

    private static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");
    // 2026-12-01 20:00 (서울). 2026학년도 중2(8)라 동의 칸이 보인다.
    private static final Instant NOW = Instant.parse("2026-12-01T11:00:00Z");
    private static final String PARENT_TOKEN = "guardian-consent-it-parent";
    private static final String STUDENT_TOKEN = "guardian-consent-it-student";

    @TestConfiguration
    static class FixedClockConfig {
        @Bean
        Clock clock() {
            return Clock.fixed(NOW, SEOUL);
        }
    }

    @Autowired private TestEntityManager em;
    @Autowired private ParentTutoringService service;

    @MockitoBean private LessonCalendar lessonCalendar;
    @MockitoBean private PushNotificationService pushNotificationService;

    @Test
    @DisplayName("학부모가 동의하면 학생 행에 동의가 남고 초대 수락(AGREED)도 함께 저장된다. 선생님 알림은 없다")
    void 동의하면_학생_초대도_수락으로_저장() {
        // given
        Participant student = givenConsentTarget();

        // when
        service.agreeGuardianConsent(PARENT_TOKEN);
        em.flush();
        em.clear();

        // then
        Participant saved = em.find(Participant.class, student.getId());
        assertThat(saved.getGuardianConsentAt()).isNotNull();
        assertThat(saved.getNotificationConsent()).isEqualTo(NotificationConsent.AGREED);
        verifyNoInteractions(pushNotificationService);
    }

    @Test
    @DisplayName("동의한 뒤 철회하면 학생 행의 동의가 비고 초대 수락도 대기(PENDING)로 저장된다")
    void 동의_뒤_철회하면_대기로_저장() {
        // given
        Participant student = givenConsentTarget();
        service.agreeGuardianConsent(PARENT_TOKEN);
        em.flush();
        em.clear();

        // when
        service.withdrawGuardianConsent(PARENT_TOKEN);
        em.flush();
        em.clear();

        // then
        Participant saved = em.find(Participant.class, student.getId());
        assertThat(saved.getGuardianConsentAt()).isNull();
        assertThat(saved.getGuardianConsentBy()).isNull();
        assertThat(saved.getNotificationConsent()).isEqualTo(NotificationConsent.PENDING);
        assertThat(saved.getNotificationConsentAt()).isNull();
    }

    @Test
    @DisplayName("동의를 철회한 뒤 학생이 예전 링크를 열어도 다시 수락되지 않고 초대 수락 기록 · 선생님 알림도 없다")
    void 철회_뒤_학생_링크를_열어도_수락_안_됨() {
        // given
        Participant student = givenConsentTarget();
        service.agreeGuardianConsent(PARENT_TOKEN);
        service.withdrawGuardianConsent(PARENT_TOKEN);
        em.flush();
        em.clear();

        // when
        service.getForStudent(STUDENT_TOKEN);
        em.flush();
        em.clear();

        // then
        Participant saved = em.find(Participant.class, student.getId());
        assertThat(saved.getNotificationConsent()).isEqualTo(NotificationConsent.PENDING);
        assertThat(em.getEntityManager()
                .createQuery("select count(s) from LinkShare s where s.participant.id = :id", Long.class)
                .setParameter("id", student.getId())
                .getSingleResult()).isZero();
        verifyNoInteractions(pushNotificationService);
    }

    // 중2 과외에 링크가 있는 학부모 · 번호가 있는 학생을 저장하고 학생을 돌려준다.
    private Participant givenConsentTarget() {
        LocalDateTime issuedAt = LocalDateTime.of(2026, 11, 1, 9, 0);
        User user = em.persist(User.createTeacher(Provider.KAKAO, "guardian-consent-it", "gc@sudam.app"));
        TeacherProfile teacher = em.persist(TeacherProfile.create(user, "한서윤", List.of(Subject.MATH), null));
        Tutoring tutoring = em.persist(Tutoring.builder()
                .teacher(teacher)
                .subjects(List.of(Subject.MATH))
                .studentName("박도윤")
                .gradeLevel(8)
                .gradeSchoolYear(2026)
                .build());
        Participant parent = Participant.createParent(tutoring, ParticipantLabel.MOTHER, "01000000002");
        parent.issueLinkToken(PARENT_TOKEN, issuedAt);
        em.persist(parent);
        Participant student = Participant.createStudent(tutoring, "01000000003");
        student.issueLinkToken(STUDENT_TOKEN, issuedAt);
        em.persist(student);
        em.flush();
        em.clear();
        return student;
    }
}
