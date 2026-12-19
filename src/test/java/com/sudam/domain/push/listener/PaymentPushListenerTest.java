package com.sudam.domain.push.listener;

import com.sudam.domain.payment.PaymentFixtures;
import com.sudam.domain.payment.entity.PaymentRequest;
import com.sudam.domain.payment.enums.PaymentProduct;
import com.sudam.domain.payment.event.PaymentRequestProcessedEvent;
import com.sudam.domain.payment.repository.PaymentRequestRepository;
import com.sudam.domain.push.service.PushNotificationService;
import com.sudam.domain.tutoring.entity.TutoringDraft;
import com.sudam.domain.tutoring.repository.TutoringDraftRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;
import java.util.Optional;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;

@ExtendWith(MockitoExtension.class)
@DisplayName("PaymentPushListener 결제 승인 푸시")
class PaymentPushListenerTest {

    private static final Long TEACHER_ID = 1L;
    private static final Long REQUEST_ID = 5L;
    private static final Long DRAFT_ID = 77L;
    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 17, 15, 0);

    @Mock
    private PaymentRequestRepository paymentRequestRepository;

    @Mock
    private TutoringDraftRepository tutoringDraftRepository;

    @Mock
    private PushNotificationService pushNotificationService;

    @InjectMocks
    private PaymentPushListener listener;

    private PaymentRequest subscriptionRequest() {
        return PaymentFixtures.request(REQUEST_ID, PaymentFixtures.teacher(TEACHER_ID, "한서윤"),
                PaymentProduct.SUBSCRIPTION, NOW);
    }

    @Test
    @DisplayName("반려면 보내지 않는다")
    void 반려() {
        // when
        listener.onProcessed(new PaymentRequestProcessedEvent(TEACHER_ID, REQUEST_ID, PaymentProduct.BUNDLE, false));

        // then
        then(pushNotificationService).should(never()).paymentApproved(any(), any(), any());
    }

    @Test
    @DisplayName("묶음 · 이용권 승인은 저장본을 조회하지 않고 보낸다")
    void 묶음_승인() {
        // when
        listener.onProcessed(new PaymentRequestProcessedEvent(TEACHER_ID, REQUEST_ID, PaymentProduct.BUNDLE, true));

        // then
        then(pushNotificationService).should().paymentApproved(TEACHER_ID, PaymentProduct.BUNDLE, null);
        then(paymentRequestRepository).should(never()).findById(any());
    }

    @Test
    @DisplayName("구독 승인은 연결된 과외 저장본의 학생 이름으로 보낸다")
    void 구독_승인() {
        // given
        PaymentRequest request = subscriptionRequest();
        request.linkTutoringDraft(DRAFT_ID);
        TutoringDraft draft = mock(TutoringDraft.class);
        given(draft.getStudentName()).willReturn("윤서아");
        given(paymentRequestRepository.findById(REQUEST_ID)).willReturn(Optional.of(request));
        given(tutoringDraftRepository.findById(DRAFT_ID)).willReturn(Optional.of(draft));

        // when
        listener.onProcessed(new PaymentRequestProcessedEvent(TEACHER_ID, REQUEST_ID, PaymentProduct.SUBSCRIPTION, true));

        // then
        then(pushNotificationService).should().paymentApproved(TEACHER_ID, PaymentProduct.SUBSCRIPTION, "윤서아");
    }

    @Test
    @DisplayName("구독 승인인데 연결된 저장본이 없으면(결제일 연장 등) 보내지 않는다")
    void 저장본_없는_구독_승인() {
        // given
        given(paymentRequestRepository.findById(REQUEST_ID)).willReturn(Optional.of(subscriptionRequest()));

        // when
        listener.onProcessed(new PaymentRequestProcessedEvent(TEACHER_ID, REQUEST_ID, PaymentProduct.SUBSCRIPTION, true));

        // then
        then(pushNotificationService).should(never()).paymentApproved(any(), any(), any());
        then(tutoringDraftRepository).should(never()).findById(any());
    }
}
