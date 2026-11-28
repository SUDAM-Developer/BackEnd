package com.sudam.domain.tutoring.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.sudam.domain.tutoring.dto.response.LastAccountResponse;
import com.sudam.domain.tutoring.entity.Tutoring;
import com.sudam.domain.tutoring.entity.TutoringPolicy;
import com.sudam.domain.tutoring.enums.PaymentTiming;
import com.sudam.domain.user.entity.TeacherProfile;
import com.sudam.domain.user.entity.User;
import com.sudam.domain.user.enums.Provider;
import com.sudam.domain.user.enums.Subject;
import com.sudam.global.config.JpaConfig;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;
import org.springframework.context.annotation.Import;

/**
 * 지난 과외 계좌 조회를 실제 MySQL로 확인한다. 어느 과외 · 어느 정책을 고르는지와 계좌번호 복호화를 본다.
 * 각 테스트는 롤백되어 데이터를 남기지 않는다.
 */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import({JpaConfig.class, LastAccountService.class})
@DisplayName("LastAccountService 지난 과외 계좌 조회 (MySQL)")
class LastAccountServiceIntegrationTest {

    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 1, 20, 0);

    @Autowired private TestEntityManager em;
    @Autowired private LastAccountService service;

    private TeacherProfile teacherA;

    @BeforeEach
    void setUp() {
        teacherA = teacher("last-account-it-a");
    }

    private TeacherProfile teacher(String providerId) {
        User user = em.persist(User.createTeacher(Provider.KAKAO, providerId, providerId + "@sudam.app"));
        return em.persist(TeacherProfile.create(user, "한서윤", List.of(Subject.MATH), null));
    }

    private Tutoring tutoring(TeacherProfile teacher) {
        return em.persist(Tutoring.builder()
                .teacher(teacher)
                .subjects(List.of(Subject.MATH))
                .studentName("박도윤")
                .gradeLevel(8)
                .gradeSchoolYear(2026)
                .build());
    }

    private void policy(Tutoring tutoring, int effectiveCycleNo, String accountNumber) {
        em.persist(TutoringPolicy.builder()
                .tutoring(tutoring)
                .effectiveCycleNo(effectiveCycleNo)
                .settlementSessionCnt(8)
                .paymentTiming(PaymentTiming.PREPAID)
                .tuitionFee(400_000)
                .bankCode("004")
                .bankName("국민은행")
                .accountNumber(accountNumber)
                .accountHolder("한서윤")
                .build());
    }

    private LastAccountResponse.Account findAccount(TeacherProfile teacher) {
        em.flush();
        em.clear();
        return service.find(teacher.getId()).account();
    }

    @Test
    @DisplayName("삭제된 과외는 건너뛰고 종료된 과외는 포함한다")
    void 삭제된_과외는_건너뛰고_종료된_과외는_포함() {
        // given
        Tutoring ended = tutoring(teacherA);
        ended.end(NOW);
        policy(ended, 1, "111122223333");
        Tutoring deleted = tutoring(teacherA);
        policy(deleted, 1, "444455556666");
        deleted.delete(NOW);

        // when
        LastAccountResponse.Account account = findAccount(teacherA);

        // then
        assertThat(account.fromTutoringId()).isEqualTo(ended.getId());
        assertThat(account.accountNumber()).isEqualTo("111122223333");
        assertThat(account.bankName()).isEqualTo("국민");
    }

    @Test
    @DisplayName("정책이 여러 개면 적용 회차가 가장 큰 정책의 계좌를 복호화해 준다")
    void 정책이_여러_개면_effectiveCycleNo가_큰_것() {
        // given
        Tutoring tutoring = tutoring(teacherA);
        policy(tutoring, 3, "999988887777");
        policy(tutoring, 1, "111122223333");

        // when
        LastAccountResponse.Account account = findAccount(teacherA);

        // then
        assertThat(account.accountNumber()).isEqualTo("999988887777");
    }

    @Test
    @DisplayName("다른 선생님 과외는 id가 더 커도 나오지 않고, 과외가 없는 선생님은 null")
    void 남의_과외는_나오지_않는다() {
        // given
        Tutoring mine = tutoring(teacherA);
        policy(mine, 1, "111122223333");
        TeacherProfile teacherB = teacher("last-account-it-b");
        Tutoring others = tutoring(teacherB);
        policy(others, 1, "444455556666");
        TeacherProfile teacherC = teacher("last-account-it-c");

        // when / then
        assertThat(findAccount(teacherA).fromTutoringId()).isEqualTo(mine.getId());
        assertThat(findAccount(teacherC)).isNull();
    }
}
