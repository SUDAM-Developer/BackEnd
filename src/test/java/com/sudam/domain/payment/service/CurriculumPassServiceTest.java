package com.sudam.domain.payment.service;

import com.sudam.domain.payment.PaymentFixtures;
import com.sudam.domain.payment.dto.response.CurriculumPassResponse;
import com.sudam.domain.payment.entity.CurriculumPass;
import com.sudam.domain.payment.enums.PaymentProduct;
import com.sudam.domain.payment.exception.PaymentException;
import com.sudam.domain.payment.repository.CurriculumPassRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;

@ExtendWith(MockitoExtension.class)
@DisplayName("CurriculumPassService 이용권 연장")
class CurriculumPassServiceTest {

    private static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");
    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 14, 12, 0);

    @Mock
    private CurriculumPassRepository curriculumPassRepository;

    private CurriculumPassService service;

    @BeforeEach
    void setUp() {
        service = new CurriculumPassService(curriculumPassRepository, Clock.fixed(NOW.atZone(SEOUL).toInstant(), SEOUL));
    }

    private CurriculumPass passOf(long teacherId) {
        var teacher = PaymentFixtures.teacher(teacherId, "한서윤");
        var request = PaymentFixtures.request(1L, teacher, PaymentProduct.CURRICULUM_PASS, NOW.minusDays(10));
        return PaymentFixtures.pass(5L, request, NOW.minusDays(10));
    }

    @Test
    @DisplayName("내 이용권을 연장하면 기한이 1개월 늘고 더는 연장할 수 없다고 돌려준다")
    void 연장() {
        // given
        given(curriculumPassRepository.findById(5L)).willReturn(Optional.of(passOf(1L)));

        // when
        CurriculumPassResponse response = service.extend(1L, 5L);

        // then
        assertThat(response.expiresAt()).isEqualTo(NOW.minusDays(10).plusMonths(2));
        assertThat(response.extended()).isTrue();
        assertThat(response.extendable()).isFalse();
    }

    @Test
    @DisplayName("다른 선생님의 이용권이면 PAYMENT404_2다")
    void 남의_이용권() {
        // given
        given(curriculumPassRepository.findById(5L)).willReturn(Optional.of(passOf(2L)));

        // when & then
        assertThatThrownBy(() -> service.extend(1L, 5L))
                .isInstanceOf(PaymentException.class)
                .extracting(e -> ((PaymentException) e).getErrorCode().getCode())
                .isEqualTo("PAYMENT404_2");
    }
}
