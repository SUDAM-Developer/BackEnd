package com.sudam.domain.schedule.repository;

import com.sudam.domain.participant.entity.Participant;
import com.sudam.domain.participant.enums.ParticipantLabel;
import com.sudam.domain.schedule.entity.CalendarSubscription;
import com.sudam.domain.schedule.entity.TeacherEvent;
import com.sudam.domain.schedule.enums.CalendarOwnerType;
import com.sudam.domain.schedule.enums.EventCategory;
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
import org.springframework.dao.DataIntegrityViolationException;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 선생님 일정 · 캘린더 구독을 실제 MySQL로 확인한다: 기간 · 과외 필터, 삭제 제외, '살아 있는 주소 1개' 유일 제약.
 * 각 테스트는 롤백되어 데이터를 남기지 않는다.
 */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import(JpaConfig.class)
@DisplayName("TeacherEvent · CalendarSubscription 레포지토리 (MySQL)")
class ScheduleTablesRepositoryTest {

    private static final LocalDate DAY = LocalDate.of(2026, 12, 18);
    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 14, 15, 0);

    @Autowired private TestEntityManager em;
    @Autowired private TeacherEventRepository eventRepository;
    @Autowired private CalendarSubscriptionRepository subscriptionRepository;

    private TeacherProfile teacher;
    private Tutoring seoa;

    @BeforeEach
    void setUp() {
        User user = em.persist(User.createTeacher(Provider.KAKAO, "schedule-tables-it", "schedule-tables@sudam.app"));
        teacher = em.persist(TeacherProfile.create(user, "한서윤", List.of(Subject.ENGLISH), null));
        seoa = em.persist(Tutoring.builder().teacher(teacher).subjects(List.of(Subject.ENGLISH)).studentName("윤서아")
                .gradeLevel(8).gradeSchoolYear(2026).build());
        em.flush();
    }

    @Test
    @DisplayName("기간 안의 지우지 않은 일정을 날짜 → 등록순으로, 과외를 고르면 그 과외 일정만 준다")
    void 기간_조회() {
        // given
        TeacherEvent consult = eventRepository.save(TeacherEvent.create(teacher, null, EventCategory.CONSULT, null, DAY,
                null, false));
        TeacherEvent exam = eventRepository.save(TeacherEvent.create(teacher, seoa, EventCategory.EXAM, null, DAY,
                "기말고사", true));
        TeacherEvent earlier = eventRepository.save(TeacherEvent.create(teacher, seoa, EventCategory.BIRTHDAY, null,
                DAY.minusDays(1), null, false));
        TeacherEvent deleted = eventRepository.save(TeacherEvent.create(teacher, null, EventCategory.ETC, null, DAY,
                null, false));
        deleted.delete(NOW);
        eventRepository.save(TeacherEvent.create(teacher, null, EventCategory.ETC, null, DAY.plusDays(30), null, false));
        em.flush();
        em.clear();

        // when
        List<TeacherEvent> all = eventRepository.findActiveIn(teacher.getId(), DAY.minusDays(1), DAY, null);
        List<TeacherEvent> seoaOnly = eventRepository.findActiveIn(teacher.getId(), DAY, DAY, seoa.getId());

        // then
        assertThat(all).extracting(TeacherEvent::getId).containsExactly(earlier.getId(), consult.getId(), exam.getId());
        assertThat(all.get(2).getTutoring().getStudentName()).isEqualTo("윤서아");
        assertThat(seoaOnly).extracting(TeacherEvent::getId).containsExactly(exam.getId());
    }

    @Test
    @DisplayName("'기타' 직접 입력 20자를 메모와 따로 저장하고 그대로 읽는다")
    void 기타_저장() {
        // given
        TeacherEvent event = eventRepository.save(TeacherEvent.create(teacher, null, EventCategory.ETC,
                "가".repeat(20), DAY, "메모", false));
        em.flush();
        em.clear();

        // when
        TeacherEvent found = eventRepository.findById(event.getId()).orElseThrow();

        // then
        assertThat(found.getCategoryOther()).isEqualTo("가".repeat(20));
        assertThat(found.getMemo()).isEqualTo("메모");
    }

    @Test
    @DisplayName("공유 일정은 그 과외의 공유를 켠 · 지우지 않은 일정만 기간 안에서 날짜 → 등록순으로 준다")
    void 공유_일정_조회() {
        // given
        Tutoring other = em.persist(Tutoring.builder().teacher(teacher).subjects(List.of(Subject.MATH))
                .studentName("김하준").gradeLevel(9).gradeSchoolYear(2026).build());
        TeacherEvent consult = eventRepository.save(TeacherEvent.create(teacher, seoa, EventCategory.CONSULT, null, DAY,
                null, true));
        TeacherEvent exam = eventRepository.save(TeacherEvent.create(teacher, seoa, EventCategory.EXAM, null,
                DAY.minusDays(2), "기말고사", true));
        eventRepository.save(TeacherEvent.create(teacher, seoa, EventCategory.BIRTHDAY, null, DAY, null, false));
        TeacherEvent deleted = eventRepository.save(TeacherEvent.create(teacher, seoa, EventCategory.EXAM, null, DAY,
                null, true));
        deleted.delete(NOW);
        eventRepository.save(TeacherEvent.create(teacher, other, EventCategory.EXAM, null, DAY, null, true));
        eventRepository.save(TeacherEvent.create(teacher, seoa, EventCategory.EXAM, null, DAY.plusDays(1), null, true));
        em.flush();
        em.clear();

        // when
        List<TeacherEvent> shared = eventRepository.findSharedIn(seoa.getId(), DAY.minusDays(2), DAY);

        // then
        assertThat(shared).extracting(TeacherEvent::getId).containsExactly(exam.getId(), consult.getId());
    }

    @Test
    @DisplayName("학부모마다 살아 있는 구독 주소는 1개이고, 참여자 폐기는 그 참여자 주소만 닫는다")
    void 학부모_구독_주소() {
        // given
        Participant mother = em.persist(Participant.createParent(seoa, ParticipantLabel.MOTHER, "01000000002"));
        Participant father = em.persist(Participant.createParent(seoa, ParticipantLabel.FATHER, "01000000003"));
        subscriptionRepository.saveAndFlush(CalendarSubscription.forParticipant(mother, "ptok-1", NOW));
        subscriptionRepository.saveAndFlush(CalendarSubscription.forParticipant(father, "ptok-2", NOW));
        subscriptionRepository.saveAndFlush(CalendarSubscription.forTeacher(teacher, "tok-1", NOW));
        assertThatThrownBy(() -> subscriptionRepository.saveAndFlush(
                CalendarSubscription.forParticipant(mother, "ptok-3", NOW)))
                .isInstanceOf(DataIntegrityViolationException.class);
        em.clear();

        // when
        int revoked = subscriptionRepository.revokeAllByParticipantId(mother.getId(), NOW);

        // then
        assertThat(revoked).isEqualTo(1);
        assertThat(subscriptionRepository.findByOwnerTypeAndParticipantIdAndRevokedAtIsNull(
                CalendarOwnerType.PARTICIPANT, mother.getId())).isEmpty();
        assertThat(subscriptionRepository.findByOwnerTypeAndParticipantIdAndRevokedAtIsNull(
                CalendarOwnerType.PARTICIPANT, father.getId())).isPresent();
        assertThat(subscriptionRepository.findByOwnerTypeAndTeacherIdAndRevokedAtIsNull(
                CalendarOwnerType.TEACHER, teacher.getId())).isPresent();
    }

    @Test
    @DisplayName("선생님마다 살아 있는 구독 주소는 1개이고, 폐기하면 새로 만들 수 있다")
    void 살아_있는_주소_1개() {
        // given
        CalendarSubscription first = subscriptionRepository.saveAndFlush(
                CalendarSubscription.forTeacher(teacher, "tok-1", NOW));

        // when & then
        assertThatThrownBy(() -> subscriptionRepository.saveAndFlush(
                CalendarSubscription.forTeacher(teacher, "tok-2", NOW)))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    @DisplayName("폐기한 뒤에는 새 주소를 만들 수 있고, 탈퇴 폐기는 살아 있는 주소를 모두 닫는다")
    void 폐기_후_재발급() {
        // given
        CalendarSubscription first = subscriptionRepository.saveAndFlush(
                CalendarSubscription.forTeacher(teacher, "tok-1", NOW));
        first.revoke(NOW);
        subscriptionRepository.flush();
        subscriptionRepository.saveAndFlush(CalendarSubscription.forTeacher(teacher, "tok-2", NOW));

        // when
        int revoked = subscriptionRepository.revokeAllByTeacherId(teacher.getId());

        // then
        assertThat(revoked).isEqualTo(1);
        assertThat(subscriptionRepository.findByOwnerTypeAndTeacherIdAndRevokedAtIsNull(CalendarOwnerType.TEACHER,
                teacher.getId())).isEmpty();
        assertThat(subscriptionRepository.findByToken("tok-2")).get()
                .satisfies(subscription -> assertThat(subscription.isRevoked()).isTrue());
    }
}
