package com.sudam.domain.push.service;

import com.sudam.domain.participant.enums.ParticipantLabel;
import com.sudam.domain.payment.enums.PaymentProduct;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.time.LocalTime;

import static org.mockito.BDDMockito.then;

@ExtendWith(MockitoExtension.class)
@DisplayName("PushNotificationService 이벤트 알림 문구")
class PushNotificationServiceTest {

    private static final Long TEACHER_ID = 1L;
    private static final String TITLE = "수담";

    @Mock
    private PushSendService pushSendService;

    @InjectMocks
    private PushNotificationService service;

    @ParameterizedTest(name = "{0} → {1}")
    @CsvSource({"MOTHER, 어머님", "FATHER, 아버님", "GUARDIAN, 보호자님"})
    @DisplayName("초대 수락은 학생 이름과 호칭으로 보낸다")
    void 초대_수락(ParticipantLabel label, String honorific) {
        // when
        service.inviteAccepted(TEACHER_ID, "윤서아", label);

        // then
        then(pushSendService).should()
                .send(TEACHER_ID, TITLE, "윤서아 " + honorific + "이 초대를 수락했어요 · 링크로 보는 중");
    }

    @Test
    @DisplayName("[입금했어요]는 학생 이름으로 보낸다")
    void 입금했어요() {
        // when
        service.paymentConfirmRequested(TEACHER_ID, "윤서아");

        // then
        then(pushSendService).should()
                .send(TEACHER_ID, TITLE, "윤서아 학부모님이 [입금했어요]를 눌렀어요 · 통장 확인 후 체크해 주세요");
    }

    @Test
    @DisplayName("보강 선택은 'M월 d일 (요일) HH:mm' 형식으로 보낸다")
    void 보강_선택() {
        // when
        service.makeupSelected(TEACHER_ID, "윤서아", LocalDate.of(2026, 12, 19), LocalTime.of(15, 0));

        // then
        then(pushSendService).should()
                .send(TEACHER_ID, TITLE, "윤서아 학부모님이 12월 19일 (토) 15:00 보강을 골랐어요 · 일정에 넣었어요");
    }

    @Test
    @DisplayName("다른 날짜 요청은 학생 이름으로 보낸다")
    void 다른_날짜_요청() {
        // when
        service.makeupOtherDateRequested(TEACHER_ID, "윤서아");

        // then
        then(pushSendService).should().send(TEACHER_ID, TITLE, "윤서아 학부모님이 다른 날짜를 요청했어요");
    }

    @ParameterizedTest(name = "{0}")
    @CsvSource(delimiter = '|', value = {
            "BUNDLE | 입금이 확인됐어요 · 소개서 전문이 열렸어요",
            "CURRICULUM_PASS | 입금이 확인됐어요 · 학생 정보를 넣고 커리큘럼을 받아 보세요",
            "SUBSCRIPTION | 구독이 시작됐어요 · 윤서아 과외를 마저 만들 수 있어요"})
    @DisplayName("결제 승인은 상품별 문구로 보낸다")
    void 결제_승인(PaymentProduct product, String body) {
        // when
        service.paymentApproved(TEACHER_ID, product, "윤서아");

        // then
        then(pushSendService).should().send(TEACHER_ID, TITLE, body);
    }
}
