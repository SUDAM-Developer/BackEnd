package com.sudam.domain.payment.entity;

import com.sudam.domain.payment.PaymentFixtures;
import com.sudam.domain.payment.enums.CurriculumPassState;
import com.sudam.domain.payment.enums.PaymentProduct;
import com.sudam.domain.payment.exception.PaymentException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("CurriculumPass 상태 · 연장")
class CurriculumPassTest {

    private static final LocalDateTime GRANTED = LocalDateTime.of(2026, 12, 14, 15, 0);

    private CurriculumPass granted() {
        PaymentRequest request = PaymentFixtures.request(1L, PaymentFixtures.teacher(1L, "한서윤"),
                PaymentProduct.CURRICULUM_PASS, GRANTED.minusHours(1));
        return CurriculumPass.grant(request, GRANTED);
    }

    @Test
    @DisplayName("지급하면 기한은 승인 시각 + 1개월이고, 기한 전은 사용 가능 · 기한이 되면 만료다")
    void 지급과_만료() {
        // when
        CurriculumPass pass = granted();

        // then
        assertThat(pass.getExpiresAt()).isEqualTo(LocalDateTime.of(2027, 1, 14, 15, 0));
        assertThat(pass.stateAt(LocalDateTime.of(2027, 1, 14, 14, 59))).isEqualTo(CurriculumPassState.AVAILABLE);
        assertThat(pass.stateAt(LocalDateTime.of(2027, 1, 14, 15, 0))).isEqualTo(CurriculumPassState.EXPIRED);
    }

    @Test
    @DisplayName("사용한 이용권은 기한과 상관없이 사용함이다")
    void 사용함() {
        // given
        CurriculumPass pass = granted();
        ReflectionTestUtils.setField(pass, "usedAt", GRANTED.plusDays(3));

        // when & then
        assertThat(pass.stateAt(GRANTED.plusMonths(2))).isEqualTo(CurriculumPassState.USED);
        assertThat(pass.isExtendableAt(GRANTED.plusDays(4))).isFalse();
    }

    @Test
    @DisplayName("연장하면 기한이 1개월 늘고 연장함으로 표시되며 다시 연장할 수 없다")
    void 연장() {
        // given
        CurriculumPass pass = granted();
        LocalDateTime now = GRANTED.plusDays(20);

        // when
        pass.extend(now);

        // then
        assertThat(pass.getExpiresAt()).isEqualTo(LocalDateTime.of(2027, 2, 14, 15, 0));
        assertThat(pass.isExtended()).isTrue();
        assertThat(pass.getExtendedAt()).isEqualTo(now);
        assertThat(pass.isExtendableAt(now)).isFalse();
        assertThatThrownBy(() -> pass.extend(now))
                .isInstanceOf(PaymentException.class)
                .extracting(e -> ((PaymentException) e).getErrorCode().getCode())
                .isEqualTo("PAYMENT409_3");
    }

    @Test
    @DisplayName("만료된 이용권은 연장할 수 없다 (PAYMENT409_3)")
    void 만료_후_연장_불가() {
        // given
        CurriculumPass pass = granted();

        // when & then
        assertThatThrownBy(() -> pass.extend(GRANTED.plusMonths(1)))
                .isInstanceOf(PaymentException.class)
                .extracting(e -> ((PaymentException) e).getErrorCode().getCode())
                .isEqualTo("PAYMENT409_3");
    }

    @Test
    @DisplayName("사용하면 '사용함 · 학생 이름'이 되고, 이미 쓰거나 만료된 이용권은 PAYMENT409_4")
    void 사용() {
        // given
        CurriculumPass pass = granted();
        LocalDateTime usedAt = GRANTED.plusDays(3);

        // when
        pass.use(usedAt, "박도윤");

        // then
        assertThat(pass.stateAt(usedAt)).isEqualTo(CurriculumPassState.USED);
        assertThat(pass.getUsedAt()).isEqualTo(usedAt);
        assertThat(pass.getUsedStudentName()).isEqualTo("박도윤");
        assertThatThrownBy(() -> pass.use(usedAt, "김하늘")).isInstanceOf(PaymentException.class)
                .extracting("errorCode.code").isEqualTo("PAYMENT409_4");
        assertThatThrownBy(() -> granted().use(GRANTED.plusMonths(1), "김하늘"))
                .isInstanceOf(PaymentException.class);
    }
}
