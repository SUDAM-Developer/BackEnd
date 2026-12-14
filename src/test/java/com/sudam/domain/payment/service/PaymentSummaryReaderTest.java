package com.sudam.domain.payment.service;

import com.sudam.domain.intro.repository.TeacherIntroRepository;
import com.sudam.domain.payment.PaymentFixtures;
import com.sudam.domain.payment.config.PaymentProperties;
import com.sudam.domain.payment.dto.response.PaymentSummary;
import com.sudam.domain.payment.entity.CurriculumPass;
import com.sudam.domain.payment.entity.PaymentRequest;
import com.sudam.domain.payment.entity.Subscription;
import com.sudam.domain.payment.enums.CurriculumPassState;
import com.sudam.domain.payment.enums.IntroState;
import com.sudam.domain.payment.enums.PaymentProduct;
import com.sudam.domain.payment.enums.PaymentRequestStatus;
import com.sudam.domain.payment.enums.SubscriptionState;
import com.sudam.domain.payment.repository.CurriculumPassRepository;
import com.sudam.domain.payment.repository.PaymentRequestRepository;
import com.sudam.domain.payment.repository.SubscriptionRepository;
import com.sudam.domain.user.entity.TeacherProfile;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;

@ExtendWith(MockitoExtension.class)
@DisplayName("PaymentSummaryReader 설정 '결제 · 이용권' 상태 계산")
class PaymentSummaryReaderTest {

    private static final Long TEACHER_ID = 1L;
    private static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");
    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 14, 12, 0);

    @Mock
    private PaymentRequestRepository paymentRequestRepository;
    @Mock
    private CurriculumPassRepository curriculumPassRepository;
    @Mock
    private SubscriptionRepository subscriptionRepository;
    @Mock
    private TeacherIntroRepository teacherIntroRepository;

    private PaymentSummaryReader reader;
    private TeacherProfile teacher;

    @BeforeEach
    void setUp() {
        Clock clock = Clock.fixed(NOW.atZone(SEOUL).toInstant(), SEOUL);
        PaymentProperties properties = new PaymentProperties(Map.of(), 7, new PaymentProperties.DepositAccount("", "", ""));
        reader = new PaymentSummaryReader(paymentRequestRepository, curriculumPassRepository, subscriptionRepository,
                teacherIntroRepository, properties, clock);
        teacher = PaymentFixtures.teacher(TEACHER_ID, "한서윤");
    }

    @Test
    @DisplayName("결제 전인데 무료 진단을 받았으면 소개서는 DIAGNOSED다")
    void 진단만_봄() {
        // given
        given(paymentRequestRepository.findByTeacherIdAndStatus(TEACHER_ID, PaymentRequestStatus.PENDING))
                .willReturn(List.of());
        given(curriculumPassRepository.findByTeacherIdOrderByExpiresAtAscIdAsc(TEACHER_ID)).willReturn(List.of());
        given(subscriptionRepository.findByTeacherId(TEACHER_ID)).willReturn(Optional.empty());
        given(teacherIntroRepository.existsByTeacherIdAndDiagnosedAtIsNotNull(TEACHER_ID)).willReturn(true);

        // when
        PaymentSummary summary = reader.summarize(teacher);

        // then
        assertThat(summary.intro().status()).isEqualTo(IntroState.DIAGNOSED);
    }

    @Test
    @DisplayName("결제 기록이 없으면 소개서 NONE, 이용권 0개, 구독 NONE이다")
    void 아무것도_없음() {
        // given
        given(paymentRequestRepository.findByTeacherIdAndStatus(TEACHER_ID, PaymentRequestStatus.PENDING))
                .willReturn(List.of());
        given(curriculumPassRepository.findByTeacherIdOrderByExpiresAtAscIdAsc(TEACHER_ID)).willReturn(List.of());
        given(subscriptionRepository.findByTeacherId(TEACHER_ID)).willReturn(Optional.empty());

        // when
        PaymentSummary summary = reader.summarize(teacher);

        // then
        assertThat(summary.intro().status()).isEqualTo(IntroState.NONE);
        assertThat(summary.passes().availableCount()).isZero();
        assertThat(summary.passes().nearestExpiresAt()).isNull();
        assertThat(summary.passes().hasPendingRequest()).isFalse();
        assertThat(summary.subscription().status()).isEqualTo(SubscriptionState.NONE);
        assertThat(summary.subscription().nextBillingOn()).isNull();
    }

    @Test
    @DisplayName("묶음 · 구독이 승인 대기면 소개서 PENDING, 이용권 · 구독 모두 승인 대기로 표시한다")
    void 승인_대기() {
        // given
        given(paymentRequestRepository.findByTeacherIdAndStatus(TEACHER_ID, PaymentRequestStatus.PENDING))
                .willReturn(List.of(
                        PaymentFixtures.request(1L, teacher, PaymentProduct.BUNDLE, NOW),
                        PaymentFixtures.request(2L, teacher, PaymentProduct.SUBSCRIPTION, NOW)));
        given(curriculumPassRepository.findByTeacherIdOrderByExpiresAtAscIdAsc(TEACHER_ID)).willReturn(List.of());
        given(subscriptionRepository.findByTeacherId(TEACHER_ID)).willReturn(Optional.empty());

        // when
        PaymentSummary summary = reader.summarize(teacher);

        // then
        assertThat(summary.intro().status()).isEqualTo(IntroState.PENDING);
        assertThat(summary.passes().hasPendingRequest()).isTrue();
        assertThat(summary.subscription().status()).isEqualTo(SubscriptionState.NONE);
        assertThat(summary.subscription().hasPendingRequest()).isTrue();
    }

    @Test
    @DisplayName("소개서 열림 · 사용 가능 · 사용함 · 만료 이용권과 유예 중 구독을 계산한다")
    void 상태_계산() {
        // given
        teacher.unlockIntro(NOW.minusDays(40));
        PaymentRequest paid = PaymentFixtures.request(1L, teacher, PaymentProduct.BUNDLE, NOW.minusDays(40));
        CurriculumPass expired = PaymentFixtures.pass(10L, paid, NOW.minusDays(40));
        CurriculumPass used = PaymentFixtures.pass(11L, paid, NOW.minusDays(10));
        ReflectionTestUtils.setField(used, "usedAt", NOW.minusDays(2));
        ReflectionTestUtils.setField(used, "usedStudentName", "김서아");
        CurriculumPass available = PaymentFixtures.pass(12L, paid, NOW.minusDays(5));
        Subscription subscription = Subscription.start(teacher, LocalDate.of(2026, 11, 10)); // 결제일 12-10, 유예 12-16까지

        given(paymentRequestRepository.findByTeacherIdAndStatus(TEACHER_ID, PaymentRequestStatus.PENDING))
                .willReturn(List.of());
        given(curriculumPassRepository.findByTeacherIdOrderByExpiresAtAscIdAsc(TEACHER_ID))
                .willReturn(List.of(expired, used, available));
        given(subscriptionRepository.findByTeacherId(TEACHER_ID)).willReturn(Optional.of(subscription));

        // when
        PaymentSummary summary = reader.summarize(teacher);

        // then
        assertThat(summary.intro().status()).isEqualTo(IntroState.UNLOCKED);
        assertThat(summary.passes().availableCount()).isEqualTo(1);
        assertThat(summary.passes().nearestExpiresAt()).isEqualTo(NOW.minusDays(5).plusMonths(1));
        assertThat(summary.passes().items()).extracting(item -> item.status())
                .containsExactly(CurriculumPassState.EXPIRED, CurriculumPassState.USED, CurriculumPassState.AVAILABLE);
        assertThat(summary.passes().items().get(1).usedStudentName()).isEqualTo("김서아");
        assertThat(summary.passes().items().get(2).extendable()).isTrue();
        assertThat(summary.subscription().status()).isEqualTo(SubscriptionState.GRACE);
        assertThat(summary.subscription().nextBillingOn()).isEqualTo(LocalDate.of(2026, 12, 10));
    }
}
