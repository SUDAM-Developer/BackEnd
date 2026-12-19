package com.sudam.domain.push.listener;

import com.sudam.domain.payment.entity.PaymentRequest;
import com.sudam.domain.payment.enums.PaymentProduct;
import com.sudam.domain.payment.event.PaymentRequestProcessedEvent;
import com.sudam.domain.payment.repository.PaymentRequestRepository;
import com.sudam.domain.push.service.PushNotificationService;
import com.sudam.domain.tutoring.repository.TutoringDraftRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * 결제 요청 승인 푸시 (T-32 ⑤ · 8.2.3). 승인 트랜잭션이 커밋된 뒤에만 보내서, 승인이 롤백되면 알림도 가지 않는다.
 */
@Component
@RequiredArgsConstructor
public class PaymentPushListener {

    private final PaymentRequestRepository paymentRequestRepository;
    private final TutoringDraftRepository tutoringDraftRepository;
    private final PushNotificationService pushNotificationService;

    /***
     * 함수 기능: 승인된 결제 요청이면 상품별 문구로 선생님께 푸시를 보낸다. 반려는 보내지 않는다.
     *          구독은 문구에 과외 저장본의 학생 이름이 들어가서, 연결된 저장본이 없으면(결제일 연장 등) 보내지 않는다.
     * @param event 결제 요청 승인 · 반려 이벤트
     */
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onProcessed(PaymentRequestProcessedEvent event) {
        // approved가 false(반려)면 바로 끝남.
        if (!event.approved()) {
            return;
        }
        // 묶음, 이용권은 학생 이름이 필요 없어서, 조회 없이 paymentApproved(teacherId, product, null)로 보냄.
        if (event.product() != PaymentProduct.SUBSCRIPTION) {
            pushNotificationService.paymentApproved(event.teacherId(), event.product(), null);
            return;
        }
        // 구독은 결제 요청 -> getTutoringDraftId -> 저장본. 끝까지 닿으면 저장본의 studentName을 넣음.
        paymentRequestRepository.findById(event.paymentRequestId())
                .map(PaymentRequest::getTutoringDraftId)
                .flatMap(tutoringDraftRepository::findById)
                .ifPresent(draft -> pushNotificationService.paymentApproved(
                        event.teacherId(), PaymentProduct.SUBSCRIPTION, draft.getStudentName()));
    }
}
