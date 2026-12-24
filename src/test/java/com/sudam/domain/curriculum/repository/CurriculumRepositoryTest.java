package com.sudam.domain.curriculum.repository;

import com.sudam.domain.consult.entity.ConsultStudent;
import com.sudam.domain.curriculum.CurriculumFixtures;
import com.sudam.domain.curriculum.entity.Curriculum;
import com.sudam.domain.curriculum.enums.CurriculumAiStatus;
import com.sudam.domain.curriculum.service.CurriculumPlan;
import com.sudam.domain.payment.entity.CurriculumPass;
import com.sudam.domain.payment.entity.PaymentRequest;
import com.sudam.domain.payment.enums.PaymentProduct;
import com.sudam.domain.payment.repository.CurriculumPassRepository;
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

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 커리큘럼을 실제 MySQL로 확인한다: JSON 왕복, 다시 만들기 제자리 덮어쓰기, 이용권 사용 순서, 탈퇴 삭제.
 * 각 테스트는 롤백되어 데이터를 남기지 않는다.
 */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import(JpaConfig.class)
@DisplayName("CurriculumRepository 커리큘럼 (MySQL)")
class CurriculumRepositoryTest {

    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 16, 15, 0);

    @Autowired private TestEntityManager em;
    @Autowired private CurriculumRepository repository;
    @Autowired private CurriculumPassRepository passRepository;

    private TeacherProfile teacher;
    private User admin;
    private ConsultStudent student;

    @BeforeEach
    void setUp() {
        User user = em.persist(User.createTeacher(Provider.KAKAO, "teacher-curr-it", "teacher-curr@sudam.app"));
        teacher = em.persist(TeacherProfile.create(user, "한서윤", List.of(Subject.MATH), null));
        admin = em.persist(User.createTeacher(Provider.KAKAO, "admin-curr-it", "admin-curr@sudam.app"));
        student = em.persist(ConsultStudent.create(teacher, CurriculumFixtures.values("계산 실수가 많아요")));
        em.flush();
    }

    private Curriculum generated() {
        CurriculumPlan plan = CurriculumFixtures.plan();
        Curriculum curriculum = repository.save(Curriculum.startFor(teacher, student, plan));
        curriculum.completeGeneration(plan, CurriculumFixtures.draft(plan.stages().size(), "AI"), NOW);
        em.flush();
        em.clear();
        return curriculum;
    }

    private CurriculumPass pass(LocalDateTime grantedAt) {
        // 승인 대기는 선생님 · 상품당 1건뿐이라(유일 제약) 승인한 요청으로 이용권을 준다.
        PaymentRequest request = em.persist(PaymentRequest.request(teacher, PaymentProduct.CURRICULUM_PASS, 9900,
                "한서윤", grantedAt));
        request.approve(admin, grantedAt);
        em.flush();
        return em.persist(CurriculumPass.grant(request, grantedAt));
    }

    @Test
    @DisplayName("저장하고 다시 읽으면 JSON(수업 구성 · 일정 제안 · 메모 반영)과 단계 · 교재 순서가 그대로다")
    void 왕복() {
        // given
        Long id = generated().getId();

        // when
        Curriculum found = repository.findById(id).orElseThrow();

        // then
        assertThat(found.getSuggestion().days()).containsExactly("수", "토");
        assertThat(found.getLessonStructure()).hasSize(4);
        assertThat(found.getMemoReflections()).hasSize(2);
        assertThat(found.getStages()).extracting(stage -> stage.getPeriodLabel())
                .containsExactly("1~2주", "3~7주", "8~10주", "11~12주");
        assertThat(found.getTextbooks()).hasSize(3);
        assertThat(repository.findTopByTeacherIdAndGeneratedAtIsNotNullAndDeletedAtIsNullOrderByIdDesc(
                teacher.getId())).map(Curriculum::getId).contains(id);
    }

    @Test
    @DisplayName("잠그고 읽은 커리큘럼을 다시 만들면 단계 · 교재를 제자리에서 덮어써 UNIQUE에 걸리지 않는다")
    void 다시_만들기_덮어쓰기() {
        // given
        Long id = generated().getId();
        Curriculum locked = repository.findByIdForUpdate(id).orElseThrow();
        locked.startGeneration();

        // when
        CurriculumPlan plan = CurriculumFixtures.plan();
        locked.completeGeneration(plan, CurriculumFixtures.draft(plan.stages().size(), "새"), NOW.plusDays(1));
        em.flush();
        em.clear();

        // then
        Curriculum found = repository.findById(id).orElseThrow();
        assertThat(found.getAiStatus()).isEqualTo(CurriculumAiStatus.DONE);
        assertThat(found.getGeneratedAt()).isEqualTo(NOW);
        assertThat(found.getStages()).extracting(stage -> stage.getName())
                .containsExactly("새 단계1", "새 단계2", "새 단계3", "새 단계4");
        assertThat(found.getTextbooks()).extracting(textbook -> textbook.getName())
                .containsExactly("새 주교재1", "새 주교재2", "새 부교재");
    }

    @Test
    @DisplayName("쓸 이용권은 미사용 · 만료 전 중 만료가 가장 가까운 것이다")
    void 이용권_순서() {
        // given
        pass(NOW.minusMonths(2));                       // 만료됨
        CurriculumPass nearest = pass(NOW.minusDays(20)); // 곧 만료
        pass(NOW.minusDays(2));                          // 나중 만료
        CurriculumPass used = pass(NOW.minusDays(25));
        used.use(NOW.minusDays(1), "김하늘");
        em.flush();

        // when & then
        assertThat(passRepository.existsByTeacherIdAndUsedAtIsNullAndExpiresAtAfter(teacher.getId(), NOW)).isTrue();
        assertThat(passRepository.findFirstByTeacherIdAndUsedAtIsNullAndExpiresAtAfterOrderByExpiresAtAscIdAsc(
                teacher.getId(), NOW)).map(CurriculumPass::getId).contains(nearest.getId());
    }

    @Test
    @DisplayName("기존 과외용 커리큘럼은 확정 전에는 과외 기준으로 찾히지 않고, 과외용 조회로만 최신 것이 나온다")
    void 기존_과외용_조회() {
        // given
        Tutoring target = em.persist(CurriculumFixtures.tutoring(teacher));
        generated();
        student = em.persist(ConsultStudent.createFor(teacher, CurriculumFixtures.values(null), target));
        generated();
        student = em.persist(ConsultStudent.createFor(teacher, CurriculumFixtures.values(null), target));
        Long latest = generated().getId();
        student = em.persist(ConsultStudent.createFor(teacher, CurriculumFixtures.values(null), target));
        repository.save(Curriculum.startFor(teacher, student, CurriculumFixtures.plan()));
        em.flush();
        em.clear();

        // when & then
        assertThat(repository.findByTutoringId(target.getId())).isEmpty();
        assertThat(forTutoring(target.getId())).map(Curriculum::getId).contains(latest);

        Curriculum linked = repository.findById(latest).orElseThrow();
        linked.linkTutoring(em.find(Tutoring.class, target.getId()), NOW);
        em.flush();
        assertThat(repository.findByTutoringId(target.getId())).map(Curriculum::getId).contains(latest);
        assertThat(forTutoring(target.getId())).map(Curriculum::getId).isPresent().get().isNotEqualTo(latest);
    }

    private Optional<Curriculum> forTutoring(Long tutoringId) {
        return repository
                .findTopByConsultStudentTargetTutoringIdAndTutoringIsNullAndGeneratedAtIsNotNullAndDeletedAtIsNullOrderByIdDesc(
                        tutoringId);
    }

    @Test
    @DisplayName("탈퇴 삭제는 단계 · 교재 → 커리큘럼 순서로 지운다")
    void 탈퇴_삭제() {
        // given
        generated();

        // when
        repository.deleteStagesByTeacherId(teacher.getId());
        repository.deleteTextbooksByTeacherId(teacher.getId());
        int deleted = repository.deleteByTeacherId(teacher.getId());

        // then
        assertThat(deleted).isEqualTo(1);
        assertThat(repository.findByConsultStudentId(student.getId())).isEmpty();
    }

    @Test
    @DisplayName("상담 학생 기준 잠금 조회는 그 학생의 커리큘럼을 돌려준다")
    void 상담_학생_잠금_조회() {
        // given
        Curriculum curriculum = generated();
        em.clear();

        // when & then
        assertThat(repository.findByConsultStudentIdForUpdate(student.getId()))
                .map(Curriculum::getId).contains(curriculum.getId());
        assertThat(repository.findByConsultStudentIdForUpdate(-1L)).isEmpty();
    }
}
