package com.sudam.domain.payment.service;

import com.sudam.domain.payment.PaymentFixtures;
import com.sudam.domain.payment.config.PaymentProperties;
import com.sudam.domain.payment.entity.Subscription;
import com.sudam.domain.payment.enums.PaymentProduct;
import com.sudam.domain.payment.enums.PaymentRequestStatus;
import com.sudam.domain.payment.enums.SubscriptionAccess;
import com.sudam.domain.payment.repository.PaymentRequestRepository;
import com.sudam.domain.payment.repository.SubscriptionRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;

@ExtendWith(MockitoExtension.class)
@DisplayName("SubscriptionAccessReader 새 과외 구독 판단")
class SubscriptionAccessReaderTest {

    private static final Long TEACHER_ID = 1L;
    private static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");
    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 14, 12, 0);

    @Mock
    private SubscriptionRepository subscriptionRepository;
    @Mock
    private PaymentRequestRepository paymentRequestRepository;

    private SubscriptionAccessReader reader;

    @BeforeEach
    void setUp() {
        PaymentProperties properties = new PaymentProperties(Map.of(), 7, new PaymentProperties.DepositAccount("", "", ""));
        reader = new SubscriptionAccessReader(subscriptionRepository, paymentRequestRepository, properties,
                Clock.fixed(NOW.atZone(SEOUL).toInstant(), SEOUL));
    }

    private void givenSubscriptionStartedOn(LocalDate startedOn) {
        given(subscriptionRepository.findByTeacherId(TEACHER_ID))
                .willReturn(Optional.of(Subscription.start(PaymentFixtures.teacher(TEACHER_ID, "한서윤"), startedOn)));
    }

    private void givenPending(boolean pending) {
        given(paymentRequestRepository.findByTeacherIdAndProductAndStatus(TEACHER_ID, PaymentProduct.SUBSCRIPTION,
                PaymentRequestStatus.PENDING))
                .willReturn(pending
                        ? Optional.of(PaymentFixtures.request(1L, PaymentFixtures.teacher(TEACHER_ID, "한서윤"),
                                PaymentProduct.SUBSCRIPTION, NOW))
                        : Optional.empty());
    }

    @Test
    @DisplayName("유예 기간(결제일 12-10 + 7일 안)이면 USABLE이다")
    void 유예_중() {
        givenSubscriptionStartedOn(LocalDate.of(2026, 11, 10));

        assertThat(reader.check(TEACHER_ID)).isEqualTo(SubscriptionAccess.USABLE);
    }

    @Test
    @DisplayName("만료된 구독에 승인 대기 요청이 있으면 PENDING이다")
    void 만료_후_승인_대기() {
        givenSubscriptionStartedOn(LocalDate.of(2026, 10, 1));
        givenPending(true);

        assertThat(reader.check(TEACHER_ID)).isEqualTo(SubscriptionAccess.PENDING);
    }

    @Test
    @DisplayName("구독이 없고 승인 대기 요청도 없으면 REQUIRED다")
    void 구독_없음() {
        given(subscriptionRepository.findByTeacherId(TEACHER_ID)).willReturn(Optional.empty());
        givenPending(false);

        assertThat(reader.check(TEACHER_ID)).isEqualTo(SubscriptionAccess.REQUIRED);
    }
}
