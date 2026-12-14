package com.sudam.domain.payment.entity;

import com.sudam.domain.payment.PaymentFixtures;
import com.sudam.domain.payment.enums.PaymentProduct;
import com.sudam.domain.payment.enums.PaymentRequestStatus;
import com.sudam.domain.payment.exception.PaymentException;
import com.sudam.domain.user.entity.User;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("PaymentRequest 승인 · 반려")
class PaymentRequestTest {

    private static final LocalDateTime REQUESTED = LocalDateTime.of(2026, 12, 14, 14, 10);
    private static final User ADMIN = PaymentFixtures.user(99L, true);

    private PaymentRequest pending() {
        return PaymentFixtures.request(1L, PaymentFixtures.teacher(1L, "한서윤"), PaymentProduct.BUNDLE, REQUESTED);
    }

    @Test
    @DisplayName("[입금했어요]로 만든 요청은 승인 대기이고 금액 · 입금자명을 스냅샷으로 둔다")
    void 요청() {
        // when
        PaymentRequest request = pending();

        // then
        assertThat(request.getStatus()).isEqualTo(PaymentRequestStatus.PENDING);
        assertThat(request.getAmount()).isEqualTo(12900);
        assertThat(request.getDepositorName()).isEqualTo("한서윤");
        assertThat(request.getRequestedAt()).isEqualTo(REQUESTED);
    }

    @Test
    @DisplayName("승인하면 처리자 · 처리 시각이 남고, 다시 승인하거나 반려하면 PAYMENT409_1이다")
    void 승인_후_재처리_불가() {
        // given
        PaymentRequest request = pending();
        LocalDateTime at = REQUESTED.plusHours(1);

        // when
        request.approve(ADMIN, at);

        // then
        assertThat(request.getStatus()).isEqualTo(PaymentRequestStatus.APPROVED);
        assertThat(request.getProcessedBy()).isSameAs(ADMIN);
        assertThat(request.getProcessedAt()).isEqualTo(at);
        assertThatThrownBy(() -> request.approve(ADMIN, at))
                .isInstanceOf(PaymentException.class)
                .extracting(e -> ((PaymentException) e).getErrorCode().getCode())
                .isEqualTo("PAYMENT409_1");
        assertThatThrownBy(() -> request.reject(ADMIN, at, null))
                .isInstanceOf(PaymentException.class)
                .extracting(e -> ((PaymentException) e).getErrorCode().getCode())
                .isEqualTo("PAYMENT409_1");
    }

    @Test
    @DisplayName("반려 사유는 앞뒤 공백을 지우고, 공백뿐이면 null로 둔다")
    void 반려_사유() {
        // given
        PaymentRequest withReason = pending();
        PaymentRequest blank = pending();

        // when
        withReason.reject(ADMIN, REQUESTED.plusHours(1), "  입금자명 다름 ");
        blank.reject(ADMIN, REQUESTED.plusHours(1), "   ");

        // then
        assertThat(withReason.getStatus()).isEqualTo(PaymentRequestStatus.REJECTED);
        assertThat(withReason.getRejectReason()).isEqualTo("입금자명 다름");
        assertThat(blank.getRejectReason()).isNull();
    }
}
