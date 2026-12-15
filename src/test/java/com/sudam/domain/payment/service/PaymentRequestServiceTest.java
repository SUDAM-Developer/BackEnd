package com.sudam.domain.payment.service;

import static org.mockito.Mockito.mock;
import com.sudam.domain.consult.exception.ConsultException;
import com.sudam.domain.consult.entity.ConsultStudent;
import com.sudam.domain.consult.repository.ConsultStudentRepository;
import com.sudam.domain.payment.PaymentFixtures;
import com.sudam.domain.payment.config.PaymentProperties;
import com.sudam.domain.payment.dto.response.CheckoutResponse;
import com.sudam.domain.payment.dto.response.PaymentRequestResponse;
import com.sudam.domain.payment.entity.PaymentRequest;
import com.sudam.domain.payment.enums.PaymentProduct;
import com.sudam.domain.payment.enums.PaymentRequestStatus;
import com.sudam.domain.payment.exception.PaymentException;
import com.sudam.domain.payment.repository.PaymentRequestRepository;
import com.sudam.domain.user.entity.TeacherProfile;
import com.sudam.domain.user.exception.UserException;
import com.sudam.domain.user.repository.TeacherProfileRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.never;

@ExtendWith(MockitoExtension.class)
@DisplayName("PaymentRequestService 결제 안내 · [입금했어요] · 입금 확인")
class PaymentRequestServiceTest {

    private static final Long TEACHER_ID = 1L;
    private static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");
    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 14, 14, 10);
    private static final PaymentProperties PROPERTIES = new PaymentProperties(
            Map.of(PaymentProduct.BUNDLE, 12900, PaymentProduct.CURRICULUM_PASS, 9900, PaymentProduct.SUBSCRIPTION, 4900),
            7,
            new PaymentProperties.DepositAccount("카카오뱅크", "3333-00-0000000", "수담(김나연)"));

    @Mock
    private PaymentRequestRepository paymentRequestRepository;
    @Mock
    private TeacherProfileRepository teacherProfileRepository;
    @Mock
    private ConsultStudentRepository consultStudentRepository;

    private PaymentRequestService service;
    private TeacherProfile teacher;

    @BeforeEach
    void setUp() {
        Clock clock = Clock.fixed(NOW.atZone(SEOUL).toInstant(), SEOUL);
        service = new PaymentRequestService(paymentRequestRepository, teacherProfileRepository, PROPERTIES, clock,
                consultStudentRepository);
        teacher = PaymentFixtures.teacher(TEACHER_ID, "한서윤");
    }

    private void givenNoPending(PaymentProduct product) {
        given(paymentRequestRepository.findByTeacherIdAndProductAndStatus(TEACHER_ID, product,
                PaymentRequestStatus.PENDING)).willReturn(Optional.empty());
    }

    @Test
    @DisplayName("[입금했어요]는 지금 가격 · 프로필 이름으로 승인 대기 요청을 새로 만든다")
    void 새_요청() {
        // given
        given(teacherProfileRepository.findByIdForUpdate(TEACHER_ID)).willReturn(Optional.of(teacher));
        givenNoPending(PaymentProduct.CURRICULUM_PASS);
        given(paymentRequestRepository.save(any(PaymentRequest.class))).willAnswer(inv -> {
            PaymentRequest saved = inv.getArgument(0);
            ReflectionTestUtils.setField(saved, "id", 50L);
            return saved;
        });

        // when
        PaymentRequestResult result = service.request(TEACHER_ID, PaymentProduct.CURRICULUM_PASS);

        // then
        assertThat(result.created()).isTrue();
        PaymentRequestResponse response = result.response();
        assertThat(response.paymentRequestId()).isEqualTo(50L);
        assertThat(response.amount()).isEqualTo(9900);
        assertThat(response.depositorName()).isEqualTo("한서윤");
        assertThat(response.status()).isEqualTo(PaymentRequestStatus.PENDING);
        assertThat(response.requestedAt()).isEqualTo(NOW);
    }

    @Test
    @DisplayName("같은 상품이 이미 승인 대기면 새로 만들지 않고 그 요청을 돌려준다")
    void 같은_상품_대기_중() {
        // given
        PaymentRequest pending = PaymentFixtures.request(40L, teacher, PaymentProduct.BUNDLE, NOW.minusHours(2));
        given(teacherProfileRepository.findByIdForUpdate(TEACHER_ID)).willReturn(Optional.of(teacher));
        given(paymentRequestRepository.findByTeacherIdAndProductAndStatus(TEACHER_ID, PaymentProduct.BUNDLE,
                PaymentRequestStatus.PENDING)).willReturn(Optional.of(pending));

        // when
        PaymentRequestResult result = service.request(TEACHER_ID, PaymentProduct.BUNDLE);

        // then
        assertThat(result.created()).isFalse();
        assertThat(result.response().paymentRequestId()).isEqualTo(40L);
        then(paymentRequestRepository).should(never()).save(any());
    }

    @Test
    @DisplayName("소개서가 이미 열렸는데 묶음을 요청하면 PAYMENT409_2이고 저장하지 않는다")
    void 소개서_열린_뒤_묶음() {
        // given
        teacher.unlockIntro(NOW.minusDays(1));
        given(teacherProfileRepository.findByIdForUpdate(TEACHER_ID)).willReturn(Optional.of(teacher));
        givenNoPending(PaymentProduct.BUNDLE);

        // when & then
        assertThatThrownBy(() -> service.request(TEACHER_ID, PaymentProduct.BUNDLE))
                .isInstanceOf(PaymentException.class)
                .extracting(e -> ((PaymentException) e).getErrorCode().getCode())
                .isEqualTo("PAYMENT409_2");
        then(paymentRequestRepository).should(never()).save(any());
    }

    @Test
    @DisplayName("프로필이 없으면 USER404_2다")
    void 프로필_없음() {
        // given
        given(teacherProfileRepository.findByIdForUpdate(TEACHER_ID)).willReturn(Optional.empty());

        // when & then
        assertThatThrownBy(() -> service.request(TEACHER_ID, PaymentProduct.SUBSCRIPTION))
                .isInstanceOf(UserException.class)
                .extracting(e -> ((UserException) e).getErrorCode().getCode())
                .isEqualTo("USER404_2");
    }

    @Test
    @DisplayName("이용권 결제 안내는 소개서가 안 열렸으면 묶음 가격을 함께 주고, 대기 중 요청 ID를 준다")
    void 이용권_안내() {
        // given
        PaymentRequest pending = PaymentFixtures.request(41L, teacher, PaymentProduct.CURRICULUM_PASS, NOW);
        given(teacherProfileRepository.findById(TEACHER_ID)).willReturn(Optional.of(teacher));
        given(paymentRequestRepository.findByTeacherIdAndProductAndStatus(TEACHER_ID, PaymentProduct.CURRICULUM_PASS,
                PaymentRequestStatus.PENDING)).willReturn(Optional.of(pending));

        // when
        CheckoutResponse response = service.checkout(TEACHER_ID, PaymentProduct.CURRICULUM_PASS);

        // then
        assertThat(response.amount()).isEqualTo(9900);
        assertThat(response.productName()).isEqualTo("커리큘럼 이용권");
        assertThat(response.depositorName()).isEqualTo("한서윤");
        assertThat(response.account().accountHolder()).isEqualTo("수담(김나연)");
        assertThat(response.introUnlocked()).isFalse();
        assertThat(response.bundleUpgradeAmount()).isEqualTo(12900);
        assertThat(response.pendingRequestId()).isEqualTo(41L);
    }

    @Test
    @DisplayName("소개서가 열린 선생님의 이용권 안내에는 묶음 업그레이드 가격이 없다")
    void 소개서_열린_이용권_안내() {
        // given
        teacher.unlockIntro(NOW.minusDays(1));
        given(teacherProfileRepository.findById(TEACHER_ID)).willReturn(Optional.of(teacher));
        givenNoPending(PaymentProduct.CURRICULUM_PASS);

        // when
        CheckoutResponse response = service.checkout(TEACHER_ID, PaymentProduct.CURRICULUM_PASS);

        // then
        assertThat(response.introUnlocked()).isTrue();
        assertThat(response.bundleUpgradeAmount()).isNull();
        assertThat(response.pendingRequestId()).isNull();
    }

    @Test
    @DisplayName("다른 선생님의 결제 요청을 조회하면 PAYMENT404_1이다")
    void 남의_요청_조회() {
        // given
        PaymentRequest others = PaymentFixtures.request(42L, PaymentFixtures.teacher(2L, "남"), PaymentProduct.BUNDLE, NOW);
        given(paymentRequestRepository.findById(42L)).willReturn(Optional.of(others));

        // when & then
        assertThatThrownBy(() -> service.get(TEACHER_ID, 42L))
                .isInstanceOf(PaymentException.class)
                .extracting(e -> ((PaymentException) e).getErrorCode().getCode())
                .isEqualTo("PAYMENT404_1");
    }

    @Test
    @DisplayName("[커리큘럼 초안 받기]에서 온 결제는 내 상담 학생을 연결하고, 남의 학생이면 CONSULT404_1, 구독이면 무시한다")
    void 상담_학생_연결() {
        // given
        ConsultStudent mine = mock(ConsultStudent.class);
        given(mine.isOwnedBy(TEACHER_ID)).willReturn(true);
        given(consultStudentRepository.findById(12L)).willReturn(Optional.of(mine));
        given(teacherProfileRepository.findByIdForUpdate(TEACHER_ID)).willReturn(Optional.of(teacher));
        givenNoPending(PaymentProduct.CURRICULUM_PASS);
        given(paymentRequestRepository.save(any(PaymentRequest.class))).willAnswer(inv -> inv.getArgument(0));

        // when
        PaymentRequestResult result = service.request(TEACHER_ID, PaymentProduct.CURRICULUM_PASS, null, 12L);

        // then
        assertThat(result.response().consultStudentId()).isEqualTo(12L);

        given(consultStudentRepository.findById(13L)).willReturn(Optional.empty());
        assertThatThrownBy(() -> service.request(TEACHER_ID, PaymentProduct.CURRICULUM_PASS, null, 13L))
                .isInstanceOf(ConsultException.class)
                .extracting("errorCode.code").isEqualTo("CONSULT404_1");
    }
}
