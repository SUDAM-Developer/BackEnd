package com.sudam.domain.tutoring.service;

import com.sudam.domain.cycle.entity.Cycle;
import com.sudam.domain.cycle.enums.CycleStatus;
import com.sudam.domain.cycle.repository.CycleRepository;
import com.sudam.domain.payment.PaymentFixtures;
import com.sudam.domain.tutoring.dto.response.TuitionChangeResponse;
import com.sudam.domain.tutoring.entity.Tutoring;
import com.sudam.domain.tutoring.entity.TutoringPolicy;
import com.sudam.domain.tutoring.enums.PaymentTiming;
import com.sudam.domain.tutoring.exception.TutoringException;
import com.sudam.domain.tutoring.exception.code.TutoringErrorCode;
import com.sudam.domain.tutoring.repository.TutoringPolicyRepository;
import com.sudam.domain.tutoring.repository.TutoringRepository;
import com.sudam.domain.user.entity.TeacherProfile;
import com.sudam.domain.user.enums.Subject;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.never;

@ExtendWith(MockitoExtension.class)
@DisplayName("TutoringPolicyService 수업료 바꾸기 (다음 사이클부터)")
class TutoringPolicyServiceTest {

    private static final Long TEACHER_ID = 1L;
    private static final Long TUTORING_ID = 31L;
    private static final LocalDate NEXT_START = LocalDate.of(2026, 12, 21);

    @Mock private TutoringRepository tutoringRepository;
    @Mock private TutoringPolicyRepository tutoringPolicyRepository;
    @Mock private CycleRepository cycleRepository;
    @Mock private NextCycleStartFinder nextCycleStartFinder;

    private TutoringPolicyService service;
    private Tutoring tutoring;
    private TutoringPolicy current;

    @BeforeEach
    void setUp() {
        service = new TutoringPolicyService(tutoringRepository, tutoringPolicyRepository, cycleRepository,
                nextCycleStartFinder);
        TeacherProfile teacher = PaymentFixtures.teacher(TEACHER_ID, "한서윤");
        tutoring = Tutoring.builder().teacher(teacher).subjects(List.of(Subject.ENGLISH)).studentName("윤서아")
                .gradeLevel(10).gradeSchoolYear(2026).build();
        ReflectionTestUtils.setField(tutoring, "id", TUTORING_ID);
        current = policy(1, 360_000, 77L);
    }

    private TutoringPolicy policy(int effectiveCycleNo, int fee, Long id) {
        TutoringPolicy policy = TutoringPolicy.builder().tutoring(tutoring).effectiveCycleNo(effectiveCycleNo)
                .settlementSessionCnt(8).paymentTiming(PaymentTiming.PREPAID).tuitionFee(fee).bankCode("004")
                .bankName("국민은행").accountNumber("123456-78-901492").accountHolder("한서윤").build();
        ReflectionTestUtils.setField(policy, "id", id);
        return policy;
    }

    private void givenInProgress(int cycleNo, TutoringPolicy... policies) {
        given(tutoringRepository.findByIdForUpdate(TUTORING_ID)).willReturn(Optional.of(tutoring));
        given(cycleRepository.findByTutoringIdAndStatus(TUTORING_ID, CycleStatus.IN_PROGRESS))
                .willReturn(Optional.of(Cycle.open(tutoring, cycleNo, LocalDateTime.of(2026, 11, 1, 10, 0))));
        given(tutoringPolicyRepository.findAllByTutoringId(TUTORING_ID)).willReturn(List.of(policies));
    }

    @Test
    @DisplayName("예정 줄이 없으면 지금 정책을 계좌까지 복사하고 수업료만 바꾼 다음 사이클 행을 만든다")
    void 새_예정_행() {
        // given
        givenInProgress(2, current);
        given(tutoringPolicyRepository.save(any(TutoringPolicy.class))).willAnswer(invocation -> {
            TutoringPolicy saved = invocation.getArgument(0);
            ReflectionTestUtils.setField(saved, "id", 90L);
            return saved;
        });
        given(nextCycleStartFinder.find(tutoring)).willReturn(Optional.of(NEXT_START));

        // when
        TuitionChangeResponse response = service.changeTuition(TEACHER_ID, TUTORING_ID, 380_000);

        // then
        ArgumentCaptor<TutoringPolicy> saved = ArgumentCaptor.forClass(TutoringPolicy.class);
        then(tutoringPolicyRepository).should().save(saved.capture());
        TutoringPolicy scheduled = saved.getValue();
        assertThat(scheduled.getEffectiveCycleNo()).isEqualTo(3);
        assertThat(scheduled.getTuitionFee()).isEqualTo(380_000);
        assertThat(scheduled.getSettlementSessionCnt()).isEqualTo(8);
        assertThat(scheduled.getPaymentTiming()).isEqualTo(PaymentTiming.PREPAID);
        assertThat(scheduled.getAccountNumber()).isEqualTo("12345678901492");
        assertThat(scheduled.getAccountHolder()).isEqualTo("한서윤");
        assertThat(current.getTuitionFee()).isEqualTo(360_000);
        assertThat(response).isEqualTo(new TuitionChangeResponse(90L, 3, NEXT_START, 380_000, 360_000, 47_500,
                false));
    }

    @Test
    @DisplayName("다음 사이클 전에 다시 바꾸면 예정 줄의 수업료만 덮어쓴다 (overwritten)")
    void 예정_행_덮어쓰기() {
        // given
        TutoringPolicy scheduled = policy(3, 380_000, 90L);
        givenInProgress(2, current, scheduled);
        given(nextCycleStartFinder.find(tutoring)).willReturn(Optional.empty());

        // when
        TuitionChangeResponse response = service.changeTuition(TEACHER_ID, TUTORING_ID, 400_000);

        // then
        then(tutoringPolicyRepository).should(never()).save(any());
        assertThat(scheduled.getTuitionFee()).isEqualTo(400_000);
        assertThat(response.policyId()).isEqualTo(90L);
        assertThat(response.overwritten()).isTrue();
        assertThat(response.effectiveFromDate()).isNull();
        assertThat(response.previousTuitionFee()).isEqualTo(360_000);
    }

    @Test
    @DisplayName("지금과 같은 수업료면 TUTORING400_7")
    void 같은_금액() {
        // given
        givenInProgress(2, current);

        // when & then
        assertThatThrownBy(() -> service.changeTuition(TEACHER_ID, TUTORING_ID, 360_000))
                .isInstanceOf(TutoringException.class)
                .extracting("errorCode").isEqualTo(TutoringErrorCode.SAME_TUITION_FEE);
    }

    @Test
    @DisplayName("종료한 과외는 TUTORING409_2, 남의 과외는 TUTORING404_2")
    void 종료_남의_과외() {
        // given
        tutoring.end(LocalDateTime.of(2026, 12, 1, 10, 0));
        given(tutoringRepository.findByIdForUpdate(TUTORING_ID)).willReturn(Optional.of(tutoring));

        // when & then
        assertThatThrownBy(() -> service.changeTuition(TEACHER_ID, TUTORING_ID, 380_000))
                .extracting("errorCode").isEqualTo(TutoringErrorCode.TUTORING_ENDED);
        assertThatThrownBy(() -> service.changeTuition(2L, TUTORING_ID, 380_000))
                .extracting("errorCode").isEqualTo(TutoringErrorCode.TUTORING_NOT_FOUND);
    }
}
