package com.sudam.domain.tutoring.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verifyNoInteractions;

import com.sudam.domain.tutoring.dto.response.LastAccountResponse;
import com.sudam.domain.tutoring.dto.response.LastAccountResponse.Account;
import com.sudam.domain.tutoring.entity.Tutoring;
import com.sudam.domain.tutoring.entity.TutoringPolicy;
import com.sudam.domain.tutoring.enums.PaymentTiming;
import com.sudam.domain.tutoring.repository.TutoringPolicyRepository;
import com.sudam.domain.tutoring.repository.TutoringRepository;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
@DisplayName("LastAccountService 지난 과외 계좌 조회")
class LastAccountServiceTest {

    private static final Long TEACHER_ID = 1L;
    private static final Long TUTORING_ID = 145L;

    @Mock TutoringRepository tutoringRepository;
    @Mock TutoringPolicyRepository policyRepository;
    @Mock Tutoring tutoring;

    @InjectMocks LastAccountService service;

    @Test
    @DisplayName("과외가 없으면 account는 null이고 정책은 조회하지 않는다")
    void 과외가_없으면_account_null() {
        // given
        given(tutoringRepository.findTopByTeacherIdAndDeletedAtIsNullOrderByIdDesc(TEACHER_ID))
                .willReturn(Optional.empty());

        // when
        LastAccountResponse result = service.find(TEACHER_ID);

        // then
        assertThat(result.account()).isNull();
        verifyNoInteractions(policyRepository);
    }

    @Test
    @DisplayName("최신 정책 계좌와 과외 id를 주고, 은행 이름은 코드의 목록 이름으로 바꾼다")
    void 최신_정책_계좌와_과외_id를_준다() {
        // given
        givenLatestPolicy("004", "국민은행");

        // when
        LastAccountResponse result = service.find(TEACHER_ID);

        // then
        assertThat(result.account()).isEqualTo(new Account("004", "국민", "110123456789", "한서윤", TUTORING_ID));
    }

    @Test
    @DisplayName("은행 코드가 없으면 저장된 이름을 그대로 준다")
    void 은행_코드가_없으면_저장된_이름() {
        // given
        givenLatestPolicy(null, "새마을금고중앙회");

        // when / then
        assertThat(service.find(TEACHER_ID).account().bankName()).isEqualTo("새마을금고중앙회");
    }

    @Test
    @DisplayName("'기타' 은행(코드 없음)은 bankCode가 null이다")
    void 기타_은행은_bankCode_null() {
        // given
        givenLatestPolicy(null, "새마을금고중앙회");

        // when / then
        assertThat(service.find(TEACHER_ID).account().bankCode()).isNull();
    }

    @Test
    @DisplayName("목록에 없는 코드면 저장된 이름을 그대로 준다")
    void 목록에_없는_코드면_저장된_이름() {
        // given
        givenLatestPolicy("999", "어떤은행");

        // when / then
        assertThat(service.find(TEACHER_ID).account().bankName()).isEqualTo("어떤은행");
    }

    private void givenLatestPolicy(String bankCode, String bankName) {
        given(tutoring.getId()).willReturn(TUTORING_ID);
        given(tutoringRepository.findTopByTeacherIdAndDeletedAtIsNullOrderByIdDesc(TEACHER_ID))
                .willReturn(Optional.of(tutoring));
        TutoringPolicy policy = TutoringPolicy.builder()
                .tutoring(tutoring)
                .effectiveCycleNo(1)
                .settlementSessionCnt(8)
                .paymentTiming(PaymentTiming.PREPAID)
                .tuitionFee(400_000)
                .bankCode(bankCode)
                .bankName(bankName)
                .accountNumber("110-123-456789")
                .accountHolder("한서윤")
                .build();
        given(policyRepository.findTopByTutoringIdOrderByEffectiveCycleNoDescIdDesc(TUTORING_ID))
                .willReturn(Optional.of(policy));
    }
}
