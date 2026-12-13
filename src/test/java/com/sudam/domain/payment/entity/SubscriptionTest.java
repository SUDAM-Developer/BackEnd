package com.sudam.domain.payment.entity;

import com.sudam.domain.payment.PaymentFixtures;
import com.sudam.domain.payment.enums.SubscriptionState;
import com.sudam.domain.payment.enums.SubscriptionStatus;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("Subscription 상태 계산 · 연장 규칙")
class SubscriptionTest {

    private static final int GRACE_DAYS = 7;
    private static final LocalDate STARTED = LocalDate.of(2026, 12, 14);

    private Subscription started() {
        return Subscription.start(PaymentFixtures.teacher(1L, "한서윤"), STARTED);
    }

    @Test
    @DisplayName("첫 승인으로 시작하면 시작일은 승인일, 다음 결제일은 승인일 + 1개월이다")
    void 시작() {
        // when
        Subscription subscription = started();

        // then
        assertThat(subscription.getStatus()).isEqualTo(SubscriptionStatus.ACTIVE);
        assertThat(subscription.getStartedOn()).isEqualTo(STARTED);
        assertThat(subscription.getNextBillingOn()).isEqualTo(LocalDate.of(2027, 1, 14));
    }

    @ParameterizedTest(name = "{0} → {1}")
    @CsvSource({
            "2027-01-13, ACTIVE",
            "2027-01-14, GRACE",
            "2027-01-20, GRACE",
            "2027-01-21, EXPIRED",
    })
    @DisplayName("결제일 전은 이용 중, 결제일부터 유예 7일 동안은 GRACE, 그 뒤는 만료다")
    void 상태_계산(LocalDate today, SubscriptionState expected) {
        // when & then
        assertThat(started().stateOn(today, GRACE_DAYS)).isEqualTo(expected);
    }

    @Test
    @DisplayName("결제일 전에 승인하면 다음 결제일에 1개월을 더한다 (미리 내면 쌓인다)")
    void 결제일_전_연장() {
        // given
        Subscription subscription = started();

        // when
        subscription.renew(LocalDate.of(2027, 1, 10), GRACE_DAYS);

        // then
        assertThat(subscription.getNextBillingOn()).isEqualTo(LocalDate.of(2027, 2, 14));
    }

    @Test
    @DisplayName("유예 기간 안에 승인해도 다음 결제일에 1개월을 더한다")
    void 유예_중_연장() {
        // given
        Subscription subscription = started();

        // when
        subscription.renew(LocalDate.of(2027, 1, 20), GRACE_DAYS);

        // then
        assertThat(subscription.getNextBillingOn()).isEqualTo(LocalDate.of(2027, 2, 14));
    }

    @Test
    @DisplayName("만료 뒤 승인하면 다음 결제일은 승인일 + 1개월이고 시작일은 그대로다")
    void 만료_후_연장() {
        // given
        Subscription subscription = started();

        // when
        subscription.renew(LocalDate.of(2027, 3, 5), GRACE_DAYS);

        // then
        assertThat(subscription.getNextBillingOn()).isEqualTo(LocalDate.of(2027, 4, 5));
        assertThat(subscription.getStartedOn()).isEqualTo(STARTED);
    }

    @Test
    @DisplayName("해지(ENDED)된 구독을 승인하면 이용 중으로 되돌리고 승인일 + 1개월로 맞춘다")
    void 해지_후_연장() {
        // given
        Subscription subscription = started();
        ReflectionTestUtils.setField(subscription, "status", SubscriptionStatus.ENDED);

        // when
        subscription.renew(LocalDate.of(2027, 1, 1), GRACE_DAYS);

        // then
        assertThat(subscription.getStatus()).isEqualTo(SubscriptionStatus.ACTIVE);
        assertThat(subscription.getNextBillingOn()).isEqualTo(LocalDate.of(2027, 2, 1));
    }
}
