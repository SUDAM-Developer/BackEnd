package com.sudam.domain.payment.service;

import com.sudam.domain.payment.PaymentFixtures;
import com.sudam.domain.payment.config.PaymentProperties;
import com.sudam.domain.payment.dto.response.AdminPaymentRequestResponse;
import com.sudam.domain.payment.entity.CurriculumPass;
import com.sudam.domain.payment.entity.PaymentRequest;
import com.sudam.domain.payment.entity.Subscription;
import com.sudam.domain.payment.enums.PaymentProduct;
import com.sudam.domain.payment.enums.PaymentRequestStatus;
import com.sudam.domain.payment.event.PaymentRequestProcessedEvent;
import com.sudam.domain.payment.exception.PaymentException;
import com.sudam.domain.payment.repository.CurriculumPassRepository;
import com.sudam.domain.payment.repository.PaymentRequestRepository;
import com.sudam.domain.payment.repository.SubscriptionRepository;
import com.sudam.domain.user.entity.TeacherProfile;
import com.sudam.domain.user.entity.User;
import com.sudam.domain.user.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

import java.time.Clock;
import java.time.LocalDate;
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
@DisplayName("AdminPaymentService 관리자 승인 · 반려")
class AdminPaymentServiceTest {

    private static final Long ADMIN_ID = 99L;
    private static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");
    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 14, 15, 2);
    private static final PaymentProperties PROPERTIES = new PaymentProperties(
            Map.of(PaymentProduct.BUNDLE, 12900, PaymentProduct.CURRICULUM_PASS, 9900, PaymentProduct.SUBSCRIPTION, 4900),
            7,
            new PaymentProperties.DepositAccount("", "", ""));

    @Mock
    private PaymentRequestRepository paymentRequestRepository;
    @Mock
    private CurriculumPassRepository curriculumPassRepository;
    @Mock
    private SubscriptionRepository subscriptionRepository;
    @Mock
    private UserRepository userRepository;
    @Mock
    private ApplicationEventPublisher eventPublisher;

    private AdminPaymentService service;
    private User admin;
    private TeacherProfile teacher;

    @BeforeEach
    void setUp() {
        Clock clock = Clock.fixed(NOW.atZone(SEOUL).toInstant(), SEOUL);
        service = new AdminPaymentService(paymentRequestRepository, curriculumPassRepository, subscriptionRepository,
                userRepository, PROPERTIES, eventPublisher, clock);
        admin = PaymentFixtures.user(ADMIN_ID, true);
        teacher = PaymentFixtures.teacher(1L, "한서윤");
    }

    private PaymentRequest givenPending(long id, PaymentProduct product) {
        PaymentRequest request = PaymentFixtures.request(id, teacher, product, NOW.minusHours(1));
        given(userRepository.findById(ADMIN_ID)).willReturn(Optional.of(admin));
        given(paymentRequestRepository.findByIdForUpdate(id)).willReturn(Optional.of(request));
        return request;
    }

    @Test
    @DisplayName("is_admin이 아닌 회원은 PAYMENT403_1이고 요청을 읽지 않는다")
    void 관리자_아님() {
        // given
        given(userRepository.findById(1L)).willReturn(Optional.of(PaymentFixtures.user(1L, false)));

        // when & then
        assertThatThrownBy(() -> service.approve(1L, 10L))
                .isInstanceOf(PaymentException.class)
                .extracting(e -> ((PaymentException) e).getErrorCode().getCode())
                .isEqualTo("PAYMENT403_1");
        then(paymentRequestRepository).should(never()).findByIdForUpdate(any());
    }

    @Test
    @DisplayName("묶음을 승인하면 소개서 전문이 열리고 이용권 1개(승인 + 1개월)가 생기며 승인 이벤트를 발행한다")
    void 묶음_승인() {
        // given
        PaymentRequest request = givenPending(10L, PaymentProduct.BUNDLE);

        // when
        AdminPaymentRequestResponse response = service.approve(ADMIN_ID, 10L);

        // then
        assertThat(response.status()).isEqualTo(PaymentRequestStatus.APPROVED);
        assertThat(request.getProcessedBy()).isSameAs(admin);
        assertThat(teacher.getIntroUnlockedAt()).isEqualTo(NOW);
        ArgumentCaptor<CurriculumPass> pass = ArgumentCaptor.forClass(CurriculumPass.class);
        then(curriculumPassRepository).should().save(pass.capture());
        assertThat(pass.getValue().getExpiresAt()).isEqualTo(NOW.plusMonths(1));
        assertThat(pass.getValue().getPaymentRequest()).isSameAs(request);
        then(eventPublisher).should().publishEvent(
                new PaymentRequestProcessedEvent(1L, 10L, PaymentProduct.BUNDLE, true));
    }

    @Test
    @DisplayName("이용권을 승인하면 이용권만 생기고 소개서는 열리지 않는다")
    void 이용권_승인() {
        // given
        givenPending(11L, PaymentProduct.CURRICULUM_PASS);

        // when
        service.approve(ADMIN_ID, 11L);

        // then
        assertThat(teacher.isIntroUnlocked()).isFalse();
        then(curriculumPassRepository).should().save(any(CurriculumPass.class));
        then(subscriptionRepository).should(never()).save(any());
    }

    @Test
    @DisplayName("첫 구독 승인은 구독을 시작한다 (시작일 = 승인일, 다음 결제일 = 승인일 + 1개월)")
    void 첫_구독_승인() {
        // given
        givenPending(12L, PaymentProduct.SUBSCRIPTION);
        given(subscriptionRepository.findByTeacherId(1L)).willReturn(Optional.empty());

        // when
        service.approve(ADMIN_ID, 12L);

        // then
        ArgumentCaptor<Subscription> saved = ArgumentCaptor.forClass(Subscription.class);
        then(subscriptionRepository).should().save(saved.capture());
        assertThat(saved.getValue().getStartedOn()).isEqualTo(LocalDate.of(2026, 12, 14));
        assertThat(saved.getValue().getNextBillingOn()).isEqualTo(LocalDate.of(2027, 1, 14));
        then(curriculumPassRepository).should(never()).save(any());
    }

    @Test
    @DisplayName("이미 구독이 있으면 새로 만들지 않고 다음 결제일을 늘린다")
    void 구독_연장_승인() {
        // given
        givenPending(13L, PaymentProduct.SUBSCRIPTION);
        Subscription existing = Subscription.start(teacher, LocalDate.of(2026, 11, 20));
        given(subscriptionRepository.findByTeacherId(1L)).willReturn(Optional.of(existing));

        // when
        service.approve(ADMIN_ID, 13L);

        // then
        assertThat(existing.getNextBillingOn()).isEqualTo(LocalDate.of(2027, 1, 20));
        then(subscriptionRepository).should(never()).save(any());
    }

    @Test
    @DisplayName("이미 처리한 요청을 다시 승인하면 PAYMENT409_1이고 효과를 다시 주지 않는다")
    void 중복_승인() {
        // given
        PaymentRequest request = givenPending(14L, PaymentProduct.CURRICULUM_PASS);
        request.approve(admin, NOW.minusMinutes(5));

        // when & then
        assertThatThrownBy(() -> service.approve(ADMIN_ID, 14L))
                .isInstanceOf(PaymentException.class)
                .extracting(e -> ((PaymentException) e).getErrorCode().getCode())
                .isEqualTo("PAYMENT409_1");
        then(curriculumPassRepository).should(never()).save(any());
        then(eventPublisher).should(never()).publishEvent(any());
    }

    @Test
    @DisplayName("반려하면 확인 못 함 · 사유가 남고 아무것도 열리지 않으며 반려 이벤트를 발행한다")
    void 반려() {
        // given
        givenPending(15L, PaymentProduct.BUNDLE);

        // when
        AdminPaymentRequestResponse response = service.reject(ADMIN_ID, 15L, "입금자명 다름");

        // then
        assertThat(response.status()).isEqualTo(PaymentRequestStatus.REJECTED);
        assertThat(response.rejectReason()).isEqualTo("입금자명 다름");
        assertThat(teacher.isIntroUnlocked()).isFalse();
        then(curriculumPassRepository).should(never()).save(any());
        then(eventPublisher).should().publishEvent(
                new PaymentRequestProcessedEvent(1L, 15L, PaymentProduct.BUNDLE, false));
    }

    @Test
    @DisplayName("없는 결제 요청을 승인하면 PAYMENT404_1이다")
    void 없는_요청() {
        // given
        given(userRepository.findById(ADMIN_ID)).willReturn(Optional.of(admin));
        given(paymentRequestRepository.findByIdForUpdate(77L)).willReturn(Optional.empty());

        // when & then
        assertThatThrownBy(() -> service.approve(ADMIN_ID, 77L))
                .isInstanceOf(PaymentException.class)
                .extracting(e -> ((PaymentException) e).getErrorCode().getCode())
                .isEqualTo("PAYMENT404_1");
    }
}
