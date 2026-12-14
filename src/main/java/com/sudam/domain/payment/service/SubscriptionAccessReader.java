package com.sudam.domain.payment.service;

import com.sudam.domain.payment.config.PaymentProperties;
import com.sudam.domain.payment.entity.PaymentRequest;
import com.sudam.domain.payment.enums.PaymentProduct;
import com.sudam.domain.payment.enums.PaymentRequestStatus;
import com.sudam.domain.payment.enums.SubscriptionAccess;
import com.sudam.domain.payment.enums.SubscriptionState;
import com.sudam.domain.payment.repository.PaymentRequestRepository;
import com.sudam.domain.payment.repository.SubscriptionRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.util.Optional;

/**
 * 과외 도메인이 구독 상태를 묻는 창구. 과외 만들기 구독 검사와 '저장해 둔 과외' 카드가 쓴다.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class SubscriptionAccessReader {

    private final SubscriptionRepository subscriptionRepository;
    private final PaymentRequestRepository paymentRequestRepository;
    private final PaymentProperties paymentProperties;
    private final Clock clock;

    /***
     * 함수 기능: 구독이 이용 중 · 유예면 USABLE, 아니면 구독 결제 승인 대기 여부로 PENDING / REQUIRED.
     *          만료돼도 새 과외 만들기만 막는다. 기존 과외의 기록 · 정산은 그대로다.
     * @param teacherId 선생님 (= users.id)
     */
    public SubscriptionAccess check(Long teacherId) {
        LocalDate today = LocalDate.now(clock);
        boolean usable = subscriptionRepository.findByTeacherId(teacherId)
                .map(found -> found.stateOn(today, paymentProperties.graceDays()))
                .filter(state -> state == SubscriptionState.ACTIVE || state == SubscriptionState.GRACE)
                .isPresent();
        if (usable) {
            return SubscriptionAccess.USABLE;
        }
        boolean pending = paymentRequestRepository.findByTeacherIdAndProductAndStatus(
                teacherId, PaymentProduct.SUBSCRIPTION, PaymentRequestStatus.PENDING).isPresent();
        return pending ? SubscriptionAccess.PENDING : SubscriptionAccess.REQUIRED;
    }

    /***
     * 함수 기능: 가장 최근 구독 결제 요청. 카드의 '확인 못 함'과 요청 ID에 쓴다.
     */
    public Optional<PaymentRequest> latestSubscriptionRequest(Long teacherId) {
        return paymentRequestRepository.findFirstByTeacherIdAndProductOrderByRequestedAtDescIdDesc(
                teacherId, PaymentProduct.SUBSCRIPTION);
    }
}
