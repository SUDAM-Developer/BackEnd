package com.sudam.domain.tutoring.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.sudam.domain.cycle.entity.Cycle;
import com.sudam.domain.participant.entity.Participant;
import com.sudam.domain.participant.enums.NotificationConsent;
import com.sudam.domain.session.entity.Session;
import com.sudam.domain.session.service.LessonCalendar;
import com.sudam.domain.tutoring.dto.response.TutoringListResponse;
import com.sudam.domain.tutoring.dto.response.TutoringListResponse.ParentStatus;
import com.sudam.domain.tutoring.entity.Tutoring;
import com.sudam.domain.tutoring.entity.TutoringPolicy;
import com.sudam.domain.tutoring.entity.TutoringSchedule;
import com.sudam.domain.tutoring.enums.PaymentTiming;
import com.sudam.domain.tutoring.enums.TutoringListStatus;
import com.sudam.domain.tutoring.enums.TutoringStatus;
import com.sudam.domain.user.entity.TeacherProfile;
import com.sudam.domain.user.entity.User;
import com.sudam.domain.user.enums.Provider;
import com.sudam.domain.user.enums.Subject;
import com.sudam.global.config.ClockConfig;
import com.sudam.global.config.JpaConfig;
import com.sudam.global.util.SchoolYear;
import jakarta.persistence.EntityManagerFactory;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;
import java.util.function.Supplier;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;
import org.springframework.context.annotation.Import;
import org.springframework.test.util.ReflectionTestUtils;

/**
 * 학생 목록 조회를 실제 MySQL로 확인한다. 필터 · 정렬 · 카드 값 · 학부모 요약 · 쿼리 수를 본다.
 * 각 테스트는 롤백되어 데이터를 남기지 않는다.
 */
@DataJpaTest(properties = "spring.jpa.properties.hibernate.generate_statistics=true")
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import({JpaConfig.class, ClockConfig.class, LessonCalendar.class, TutoringListService.class})
@DisplayName("TutoringListService 학생 목록 조회 (MySQL)")
class TutoringListServiceIntegrationTest {

    @Autowired private TestEntityManager em;
    @Autowired private EntityManagerFactory entityManagerFactory;
    @Autowired private TutoringListService service;
    @Autowired private Clock clock;

    private LocalDate today;
    private TeacherProfile teacherA;

    @BeforeEach
    void setUp() {
        today = LocalDate.now(clock);
        teacherA = teacher("tutoring-list-it-a");
    }

    @Test
    @DisplayName("과외가 없으면 activeCount 0, items는 빈 목록이다")
    void 과외가_없으면_빈_목록() {
        // when
        TutoringListResponse response = find(teacherA, TutoringListStatus.ACTIVE);

        // then
        assertThat(response.activeCount()).isZero();
        assertThat(response.items()).isEmpty();
    }

    @Test
    @DisplayName("기본(ACTIVE)은 수업 중 과외만 id 오름차순으로, 남의 과외 · 삭제 과외는 빼고 준다")
    void ACTIVE는_수업_중_과외만_id_오름차순() {
        // given
        Fixture fixture = mixedTutorings();

        // when
        TutoringListResponse response = find(teacherA, TutoringListStatus.ACTIVE);

        // then
        assertThat(response.items()).extracting(TutoringListResponse.Item::tutoringId)
                .containsExactly(fixture.active1().getId(), fixture.active2().getId());
        assertThat(response.activeCount()).isEqualTo(2);
    }

    @Test
    @DisplayName("ENDED는 종료 과외만 주고, activeCount는 필터와 상관없이 수업 중 과외 수다")
    void ENDED_필터에도_activeCount는_수업_중_수() {
        // given
        Fixture fixture = mixedTutorings();

        // when
        TutoringListResponse response = find(teacherA, TutoringListStatus.ENDED);

        // then
        assertThat(response.items()).extracting(TutoringListResponse.Item::tutoringId)
                .containsExactly(fixture.ended().getId());
        assertThat(response.items().getFirst().status()).isEqualTo(TutoringStatus.ENDED);
        assertThat(response.activeCount()).isEqualTo(2);
    }

    @Test
    @DisplayName("ALL은 수업 중 · 종료 과외를 모두 주고, 삭제 과외 · 남의 과외는 뺀다")
    void ALL은_수업_중과_종료_모두() {
        // given
        Fixture fixture = mixedTutorings();

        // when
        TutoringListResponse response = find(teacherA, TutoringListStatus.ALL);

        // then
        assertThat(response.items()).extracting(TutoringListResponse.Item::tutoringId)
                .containsExactly(fixture.active1().getId(), fixture.ended().getId(), fixture.active2().getId());
    }

    @Test
    @DisplayName("카드 값: 학년 라벨 · 과목 이름 · 오늘 일정(요일 순) · 진행 중 사이클 숫자")
    void 카드_값() {
        // given
        Tutoring tutoring = em.persist(Tutoring.builder().teacher(teacherA)
                .subjects(List.of(Subject.MATH, Subject.ENGLISH)).studentName("윤서아")
                .gradeLevel(10).gradeSchoolYear(SchoolYear.of(today)).build());
        policy(tutoring);
        schedule(tutoring, 3, LocalTime.of(18, 0), LocalTime.of(19, 30), today.minusDays(30));
        TutoringSchedule monday = schedule(tutoring, 1, LocalTime.of(18, 0), LocalTime.of(19, 30), today.minusDays(30));
        Cycle cycle = em.persist(Cycle.open(tutoring, 1, LocalDateTime.now(clock).minusDays(30)));
        LocalDate lastMonday = today.minusDays(today.getDayOfWeek().getValue() - 1L).minusWeeks(1);
        for (int week = 0; week < 3; week++) {
            em.persist(Session.completeRegular(tutoring, cycle, monday, lastMonday.minusWeeks(week)));
        }

        // when
        TutoringListResponse.Item item = find(teacherA, TutoringListStatus.ACTIVE).items().getFirst();

        // then
        assertThat(item.studentName()).isEqualTo("윤서아");
        assertThat(item.gradeLevel()).isEqualTo(10);
        assertThat(item.gradeLabel()).isEqualTo("고1");
        assertThat(item.subjectName()).isEqualTo("영어 · 수학");
        assertThat(item.schedules()).extracting(TutoringListResponse.ScheduleItem::dayOfWeek).containsExactly(1, 3);
        assertThat(item.schedules().getFirst().startTime()).isEqualTo(LocalTime.of(18, 0));
        assertThat(item.cycle()).isEqualTo(new TutoringListResponse.CycleItem(1, 3, 8));
    }

    @Test
    @DisplayName("일정은 오늘 적용 중인 것만 준다 (어제 끝난 옛 일정은 뺀다)")
    void 오늘_적용_중인_일정만() {
        // given
        Tutoring tutoring = tutoring(teacherA);
        TutoringSchedule old = schedule(tutoring, 2, LocalTime.of(17, 0), LocalTime.of(18, 0), today.minusDays(30));
        ReflectionTestUtils.setField(old, "effectiveTo", today.minusDays(1));
        schedule(tutoring, 4, LocalTime.of(19, 0), LocalTime.of(20, 0), today);

        // when
        TutoringListResponse.Item item = find(teacherA, TutoringListStatus.ACTIVE).items().getFirst();

        // then
        assertThat(item.schedules()).extracting(TutoringListResponse.ScheduleItem::dayOfWeek).containsExactly(4);
    }

    @Test
    @DisplayName("학부모가 한 명이라도 동의하면 ACCEPTED다")
    void 한_명이라도_동의하면_ACCEPTED() {
        // given
        Tutoring tutoring = tutoring(teacherA);
        parent(tutoring, NotificationConsent.PENDING, false);
        parent(tutoring, NotificationConsent.AGREED, false);

        // when & then
        assertThat(find(teacherA, TutoringListStatus.ACTIVE).items().getFirst().parentStatus())
                .isEqualTo(ParentStatus.ACCEPTED);
    }

    @Test
    @DisplayName("동의한 학부모가 없거나(대기 · 거부) 동의한 학부모가 삭제됐으면 PENDING이다")
    void 동의한_학부모가_없으면_PENDING() {
        // given
        Tutoring pendingOnly = tutoring(teacherA);
        parent(pendingOnly, NotificationConsent.PENDING, false);
        parent(pendingOnly, NotificationConsent.REJECTED, false);
        Tutoring agreedRemoved = tutoring(teacherA);
        parent(agreedRemoved, NotificationConsent.AGREED, true);

        // when
        List<TutoringListResponse.Item> items = find(teacherA, TutoringListStatus.ACTIVE).items();

        // then
        assertThat(items).extracting(TutoringListResponse.Item::parentStatus)
                .containsExactly(ParentStatus.PENDING, ParentStatus.PENDING);
    }

    @Test
    @DisplayName("진행 중 사이클이 없는 종료 과외도 예외 없이 나오고, 사이클은 다음 번호 · 인정 0이다")
    void 종료_과외도_목록에_나온다() {
        // given
        Tutoring tutoring = tutoring(teacherA);
        Cycle cycle = em.persist(Cycle.open(tutoring, 1, LocalDateTime.now(clock).minusDays(30)));
        cycle.settle(LocalDateTime.now(clock).minusDays(1));
        tutoring.end(LocalDateTime.now(clock).minusDays(1));

        // when
        TutoringListResponse.Item item = find(teacherA, TutoringListStatus.ENDED).items().getFirst();

        // then
        assertThat(item.cycle().cycleNo()).isEqualTo(2);
        assertThat(item.cycle().recognizedCount()).isZero();
    }

    @Test
    @DisplayName("과외가 1개든 4개든 같은 수의 쿼리로 끝난다")
    void 쿼리_수는_과외_수와_무관하다() {
        // given
        TeacherProfile oneTeacher = teacher("tutoring-list-it-one");
        fullTutoring(oneTeacher);
        TeacherProfile fourTeacher = teacher("tutoring-list-it-four");
        for (int i = 0; i < 4; i++) {
            fullTutoring(fourTeacher);
        }

        // when
        long one = countQueries(() -> service.find(oneTeacher.getId(), TutoringListStatus.ACTIVE));
        TutoringListResponse[] four = new TutoringListResponse[1];
        long fourCount = countQueries(() -> four[0] = service.find(fourTeacher.getId(), TutoringListStatus.ACTIVE));

        // then
        assertThat(four[0].items()).hasSize(4);
        assertThat(fourCount).isEqualTo(one);
    }

    private record Fixture(Tutoring active1, Tutoring active2, Tutoring ended) {
    }

    // A선생님: 수업 중 2 · 종료 1 · 삭제 1, 다른 선생님: 수업 중 1.
    private Fixture mixedTutorings() {
        Tutoring active1 = tutoring(teacherA);
        Tutoring ended = tutoring(teacherA);
        ended.end(LocalDateTime.now(clock).minusDays(1));
        Tutoring active2 = tutoring(teacherA);
        tutoring(teacherA).delete(LocalDateTime.now(clock).minusDays(1));
        tutoring(teacher("tutoring-list-it-b"));
        return new Fixture(active1, active2, ended);
    }

    private TutoringListResponse find(TeacherProfile teacher, TutoringListStatus status) {
        em.flush();
        em.clear();
        return service.find(teacher.getId(), status);
    }

    // 영속성 컨텍스트를 비운 뒤 실행해 1차 캐시 없이 실제로 나가는 쿼리만 센다.
    private long countQueries(Supplier<?> call) {
        em.flush();
        em.clear();
        Statistics statistics = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
        statistics.clear();
        call.get();
        return statistics.getPrepareStatementCount();
    }

    private TeacherProfile teacher(String providerId) {
        User user = em.persist(User.createTeacher(Provider.KAKAO, providerId, providerId + "@sudam.app"));
        return em.persist(TeacherProfile.create(user, "한서윤", List.of(Subject.ENGLISH), null));
    }

    // 정책(정산 8회)만 있는 최소 과외.
    private Tutoring tutoring(TeacherProfile teacher) {
        Tutoring tutoring = em.persist(Tutoring.builder().teacher(teacher).subjects(List.of(Subject.ENGLISH))
                .studentName("박도윤").gradeLevel(8).gradeSchoolYear(SchoolYear.of(today)).build());
        policy(tutoring);
        return tutoring;
    }

    // 일정 · 사이클 · 인정 회차 · 학부모를 모두 가진 과외 (쿼리 수 비교용).
    private void fullTutoring(TeacherProfile teacher) {
        Tutoring tutoring = tutoring(teacher);
        TutoringSchedule schedule = schedule(tutoring, today.getDayOfWeek().getValue(),
                LocalTime.of(18, 0), LocalTime.of(19, 0), today.minusDays(30));
        Cycle cycle = em.persist(Cycle.open(tutoring, 1, LocalDateTime.now(clock).minusDays(30)));
        em.persist(Session.completeRegular(tutoring, cycle, schedule, today.minusWeeks(1)));
        parent(tutoring, NotificationConsent.AGREED, false);
    }

    private void policy(Tutoring tutoring) {
        em.persist(TutoringPolicy.builder().tutoring(tutoring).effectiveCycleNo(1).settlementSessionCnt(8)
                .paymentTiming(PaymentTiming.POSTPAID).tuitionFee(300_000).bankName("국민")
                .accountNumber("123456789012").accountHolder("한서윤").build());
    }

    private TutoringSchedule schedule(Tutoring tutoring, int dayOfWeek, LocalTime start, LocalTime end,
                                      LocalDate effectiveFrom) {
        return em.persist(TutoringSchedule.builder().tutoring(tutoring).dayOfWeek(dayOfWeek)
                .startTime(start).endTime(end).effectiveFrom(effectiveFrom).build());
    }

    // 동의 상태를 바꾸는 엔티티 메서드가 아직 없어(링크 첫 입장 기능 몫) 테스트에서만 필드를 직접 바꾼다.
    private void parent(Tutoring tutoring, NotificationConsent consent, boolean removed) {
        Participant parent = em.persist(Participant.createParent(tutoring, null, "01012345678"));
        ReflectionTestUtils.setField(parent, "notificationConsent", consent);
        if (removed) {
            parent.remove(LocalDateTime.now(clock).minusDays(1));
        }
    }
}
