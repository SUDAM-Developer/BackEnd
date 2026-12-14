package com.sudam.domain.payment.service;

import com.sudam.domain.intro.repository.TeacherIntroRepository;
import com.sudam.domain.payment.config.PaymentProperties;
import com.sudam.domain.payment.dto.response.CurriculumPassResponse;
import com.sudam.domain.payment.dto.response.PaymentSummary;
import com.sudam.domain.payment.entity.PaymentRequest;
import com.sudam.domain.payment.enums.CurriculumPassState;
import com.sudam.domain.payment.enums.IntroState;
import com.sudam.domain.payment.enums.PaymentProduct;
import com.sudam.domain.payment.enums.PaymentRequestStatus;
import com.sudam.domain.payment.enums.SubscriptionState;
import com.sudam.domain.payment.repository.CurriculumPassRepository;
import com.sudam.domain.payment.repository.PaymentRequestRepository;
import com.sudam.domain.payment.repository.SubscriptionRepository;
import com.sudam.domain.user.entity.TeacherProfile;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 설정 '결제 · 이용권'(1.2.5)의 상태를 계산한다. 상태는 저장하지 않고 조회 시각 기준으로 계산한다 (ERD 공통 규칙).
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class PaymentSummaryReader {

    private final PaymentRequestRepository paymentRequestRepository;
    private final CurriculumPassRepository curriculumPassRepository;
    private final SubscriptionRepository subscriptionRepository;
    private final TeacherIntroRepository teacherIntroRepository;
    private final PaymentProperties paymentProperties;
    private final Clock clock;

    /***
     * 함수 기능: 선생님의 소개서 · 이용권 · 구독 상태를 한 번에 계산한다 (쿼리 3~4개, 진단 여부는 필요할 때만).
     * @param profile 이미 읽어 둔 선생님 프로필
     */
    public PaymentSummary summarize(TeacherProfile profile) {
        Long teacherId = profile.getId();
        LocalDateTime now = LocalDateTime.now(clock);

        Set<PaymentProduct> pendingProducts = paymentRequestRepository
                .findByTeacherIdAndStatus(teacherId, PaymentRequestStatus.PENDING).stream()
                .map(PaymentRequest::getProduct)
                .collect(Collectors.toCollection(() -> EnumSet.noneOf(PaymentProduct.class)));

        return new PaymentSummary(
                intro(profile, pendingProducts),
                passes(teacherId, pendingProducts, now),
                subscription(teacherId, pendingProducts, now));
    }

    private PaymentSummary.Intro intro(TeacherProfile profile, Set<PaymentProduct> pendingProducts) {
        boolean unlocked = profile.isIntroUnlocked();
        boolean bundlePending = pendingProducts.contains(PaymentProduct.BUNDLE);
        // 진단 여부는 앞 두 상태가 아닐 때만 본다 (쿼리 1개 아끼기).
        boolean diagnosed = !unlocked && !bundlePending
                && teacherIntroRepository.existsByTeacherIdAndDiagnosedAtIsNotNull(profile.getId());
        IntroState state = IntroState.of(unlocked, bundlePending, diagnosed);
        return new PaymentSummary.Intro(state, profile.getIntroUnlockedAt());
    }

    private PaymentSummary.Passes passes(Long teacherId, Set<PaymentProduct> pendingProducts, LocalDateTime now) {
        List<CurriculumPassResponse> items = curriculumPassRepository
                .findByTeacherIdOrderByExpiresAtAscIdAsc(teacherId).stream()
                .map(pass -> CurriculumPassResponse.of(pass, now))
                .toList();
        List<CurriculumPassResponse> available = items.stream()
                .filter(item -> item.status() == CurriculumPassState.AVAILABLE)
                .toList();
        // 묶음 결제도 승인되면 이용권이 생기므로 승인 대기로 본다.
        boolean hasPendingRequest = pendingProducts.contains(PaymentProduct.BUNDLE)
                || pendingProducts.contains(PaymentProduct.CURRICULUM_PASS);

        return new PaymentSummary.Passes(
                available.size(),
                available.isEmpty() ? null : available.getFirst().expiresAt(),
                hasPendingRequest,
                items);
    }

    private PaymentSummary.Subscription subscription(Long teacherId, Set<PaymentProduct> pendingProducts,
                                                     LocalDateTime now) {
        boolean hasPendingRequest = pendingProducts.contains(PaymentProduct.SUBSCRIPTION);
        return subscriptionRepository.findByTeacherId(teacherId)
                .map(found -> new PaymentSummary.Subscription(
                        found.stateOn(now.toLocalDate(), paymentProperties.graceDays()),
                        found.getNextBillingOn(),
                        hasPendingRequest))
                .orElseGet(() -> new PaymentSummary.Subscription(SubscriptionState.NONE, null, hasPendingRequest));
    }
}
