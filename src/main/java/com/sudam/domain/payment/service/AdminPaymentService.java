package com.sudam.domain.payment.service;

import com.sudam.domain.payment.config.PaymentProperties;
import com.sudam.domain.payment.dto.response.AdminPaymentRequestPageResponse;
import com.sudam.domain.payment.dto.response.AdminPaymentRequestResponse;
import com.sudam.domain.payment.entity.CurriculumPass;
import com.sudam.domain.payment.entity.PaymentRequest;
import com.sudam.domain.payment.entity.Subscription;
import com.sudam.domain.payment.enums.PaymentRequestStatus;
import com.sudam.domain.payment.event.PaymentRequestProcessedEvent;
import com.sudam.domain.payment.exception.PaymentException;
import com.sudam.domain.payment.exception.code.PaymentErrorCode;
import com.sudam.domain.payment.repository.CurriculumPassRepository;
import com.sudam.domain.payment.repository.PaymentRequestRepository;
import com.sudam.domain.payment.repository.SubscriptionRepository;
import com.sudam.domain.user.entity.TeacherProfile;
import com.sudam.domain.user.entity.User;
import com.sudam.domain.user.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;

/**
 * 관리자 입금 승인 (11.5.4). 운영자(users.is_admin)가 통장을 확인하고 결제 요청을 승인 · 반려한다.
 * 승인 효과(소개서 열기 · 이용권 지급 · 구독 생성/연장)와 처리자 기록은 한 트랜잭션에서 처리하고, DB를 직접 고치지 않는다.
 */
@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class AdminPaymentService {

    private final PaymentRequestRepository paymentRequestRepository;
    private final CurriculumPassRepository curriculumPassRepository;
    private final SubscriptionRepository subscriptionRepository;
    private final UserRepository userRepository;
    private final PaymentProperties paymentProperties;
    private final ApplicationEventPublisher eventPublisher;
    private final Clock clock;

    /***
     * 함수 기능: 관리자 목록. 승인 대기 먼저 오래된 순, 처리된 요청은 최근 처리 순.
     * @param status 상태로 거를 때 (null이면 전체)
     * @param page 0부터
     * @param size 1~100 (컨트롤러가 검증)
     */
    public AdminPaymentRequestPageResponse list(Long adminId, PaymentRequestStatus status, int page, int size) {
        requireAdmin(adminId);
        Page<PaymentRequest> found = paymentRequestRepository.findForAdmin(status, PageRequest.of(page, size));
        return new AdminPaymentRequestPageResponse(
                found.getContent().stream().map(AdminPaymentRequestResponse::from).toList(),
                page, size, found.getTotalElements(), found.hasNext());
    }

    /***
     * 함수 기능: 결제 요청을 승인하고 상품에 맞는 효과를 준다.
     *          묶음 = 소개서 전문 열기 + 이용권 1개, 이용권 = 이용권 1개, 구독 = 첫 승인이면 시작 / 이후는 결제일 연장.
     *          요청 행을 잠그고 승인 대기인지 확인하므로 같은 요청을 두 번 승인해도 한 번만 처리된다 (두 번째는 PAYMENT409_1).
     */
    @Transactional
    public AdminPaymentRequestResponse approve(Long adminId, Long paymentRequestId) {
        User admin = requireAdmin(adminId);
        PaymentRequest request = findForUpdate(paymentRequestId);
        LocalDateTime now = LocalDateTime.now(clock);

        request.approve(admin, now);
        applyApproval(request, now);

        eventPublisher.publishEvent(new PaymentRequestProcessedEvent(
                request.getTeacher().getId(), request.getId(), request.getProduct(), true));
        // MDC의 userId는 관리자라서 결제한 선생님을 따로 남긴다.
        log.info("[결제 승인] paymentRequestId={}, teacherId={}, product={}",
                request.getId(), request.getTeacher().getId(), request.getProduct());
        return AdminPaymentRequestResponse.from(request);
    }

    /***
     * 함수 기능: 결제 요청을 반려('확인 못 함')한다. 선생님은 다시 [입금했어요]를 눌러 새 요청을 만든다.
     * @param reason 반려 사유 (선택)
     */
    @Transactional
    public AdminPaymentRequestResponse reject(Long adminId, Long paymentRequestId, String reason) {
        User admin = requireAdmin(adminId);
        PaymentRequest request = findForUpdate(paymentRequestId);

        request.reject(admin, LocalDateTime.now(clock), reason);

        eventPublisher.publishEvent(new PaymentRequestProcessedEvent(
                request.getTeacher().getId(), request.getId(), request.getProduct(), false));
        // 거절 사유는 자유 입력이라 남기지 않는다.
        log.info("[결제 거절] paymentRequestId={}, teacherId={}, product={}",
                request.getId(), request.getTeacher().getId(), request.getProduct());
        return AdminPaymentRequestResponse.from(request);
    }

    private void applyApproval(PaymentRequest request, LocalDateTime now) {
        TeacherProfile teacher = request.getTeacher();
        switch (request.getProduct()) {
            case BUNDLE -> {
                teacher.unlockIntro(now);
                curriculumPassRepository.save(CurriculumPass.grant(request, now));
            }
            case CURRICULUM_PASS -> curriculumPassRepository.save(CurriculumPass.grant(request, now));
            case SUBSCRIPTION -> subscriptionRepository.findByTeacherId(teacher.getId()).ifPresentOrElse(
                    subscription -> subscription.renew(now.toLocalDate(), paymentProperties.graceDays()),
                    () -> subscriptionRepository.save(Subscription.start(teacher, now.toLocalDate())));
        }
    }

    private PaymentRequest findForUpdate(Long paymentRequestId) {
        return paymentRequestRepository.findByIdForUpdate(paymentRequestId)
                .orElseThrow(() -> new PaymentException(PaymentErrorCode.PAYMENT_REQUEST_NOT_FOUND));
    }

    // 권한은 토큰의 역할이 아니라 DB의 is_admin으로 본다. DB에서 켜면 재로그인 없이 바로 반영된다.
    private User requireAdmin(Long userId) {
        return userRepository.findById(userId)
                .filter(User::isAdmin)
                .orElseThrow(() -> new PaymentException(PaymentErrorCode.NOT_ADMIN));
    }
}
