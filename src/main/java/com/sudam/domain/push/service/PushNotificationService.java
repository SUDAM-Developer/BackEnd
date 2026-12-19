package com.sudam.domain.push.service;

import com.sudam.domain.participant.enums.ParticipantLabel;
import com.sudam.domain.payment.enums.PaymentProduct;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.time.format.TextStyle;
import java.util.Locale;

/**
 * 선생님 이벤트 알림 문구 (Figma S22 · T-32 ⑤). 알림마다 문구를 만들어 PushSendService로 보낸다.
 * 누르면 열 화면(url)은 보내지 않는다 (#162).
 */
@Service
@RequiredArgsConstructor
public class PushNotificationService {

    private static final String TITLE = "수담";
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm");

    private final PushSendService pushSendService;

    // 예: 민준 어머님이 초대를 수락했어요 · 링크로 보는 중
    public void inviteAccepted(Long teacherId, String studentName, ParticipantLabel label) {
        send(teacherId, studentName + " " + honorific(label) + "이 초대를 수락했어요 · 링크로 보는 중");
    }

    public void paymentConfirmRequested(Long teacherId, String studentName) {
        send(teacherId, studentName + " 학부모님이 [입금했어요]를 눌렀어요 · 통장 확인 후 체크해 주세요");
    }

    // 예: 민준 학부모님이 12월 20일 (토) 15:00 보강을 골랐어요 · 일정에 넣었어요
    public void makeupSelected(Long teacherId, String studentName, LocalDate date, LocalTime startTime) {
        send(teacherId, studentName + " 학부모님이 " + koreanDate(date) + " " + startTime.format(TIME)
                + " 보강을 골랐어요 · 일정에 넣었어요");
    }

    public void makeupOtherDateRequested(Long teacherId, String studentName) {
        send(teacherId, studentName + " 학부모님이 다른 날짜를 요청했어요");
    }

    /***
     * 함수 기능: 결제 승인 알림을 상품별 문구로 보낸다.
     * @param studentName 구독일 때만 쓴다 (승인된 요청에 연결된 과외 저장본의 학생 이름)
     */
    public void paymentApproved(Long teacherId, PaymentProduct product, String studentName) {
        send(teacherId, switch (product) {
            case BUNDLE -> "입금이 확인됐어요 · 소개서 전문이 열렸어요";
            case CURRICULUM_PASS -> "입금이 확인됐어요 · 학생 정보를 넣고 커리큘럼을 받아 보세요";
            case SUBSCRIPTION -> "구독이 시작됐어요 · " + studentName + " 과외를 마저 만들 수 있어요";
        });
    }

    private void send(Long teacherId, String body) {
        // TeacherProfile.id는 @MapsId로 users.id와 같다.
        pushSendService.send(teacherId, TITLE, body);
    }

    private static String honorific(ParticipantLabel label) {
        return switch (label) {
            case MOTHER -> "어머님";
            case FATHER -> "아버님";
            case GUARDIAN -> "보호자님";
        };
    }

    // 예: 12월 20일 (토)
    private static String koreanDate(LocalDate date) {
        return date.getMonthValue() + "월 " + date.getDayOfMonth() + "일 ("
                + date.getDayOfWeek().getDisplayName(TextStyle.SHORT, Locale.KOREAN) + ")";
    }
}
