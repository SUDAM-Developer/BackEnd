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
 * 선생님 알림 문구 (Figma S22 · T-32 ⑤). 이벤트 알림(#162)과 스케줄 알림(#163)의 문구를 만들어 PushSendService로 보낸다.
 * 알림마다 누르면 열 앱 화면 경로(url)를 함께 보낸다 (프론트 서비스 워커 허용 경로).
 */
@Service
@RequiredArgsConstructor
public class PushNotificationService {

    private static final String TITLE = "수담";
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm");
    private static final String HOME = "/home";
    private static final String SCHEDULE = "/schedule";
    private static final String INCOME = "/income";

    private final PushSendService pushSendService;

    // 예: 민준 어머님이 초대를 수락했어요 · 링크로 보는 중
    public void inviteAccepted(Long teacherId, Long tutoringId, String studentName, ParticipantLabel label) {
        send(teacherId, studentName + " " + honorific(label) + "이 초대를 수락했어요 · 링크로 보는 중",
                student(tutoringId));
    }

    // 예: 민준 학생이 초대를 수락했어요 · 링크로 보는 중 (가안 문구, Figma S22에 학생 예시 없음)
    public void studentInviteAccepted(Long teacherId, Long tutoringId, String studentName) {
        send(teacherId, studentName + " 학생이 초대를 수락했어요 · 링크로 보는 중", student(tutoringId));
    }

    public void paymentConfirmRequested(Long teacherId, String studentName) {
        send(teacherId, studentName + " 학부모님이 [입금했어요]를 눌렀어요 · 통장 확인 후 체크해 주세요", INCOME);
    }

    // 예: 민준 학부모님이 12월 20일 (토) 15:00 보강을 골랐어요 · 일정에 넣었어요
    public void makeupSelected(Long teacherId, String studentName, LocalDate date, LocalTime startTime) {
        send(teacherId, studentName + " 학부모님이 " + koreanDate(date) + " " + startTime.format(TIME)
                + " 보강을 골랐어요 · 일정에 넣었어요", SCHEDULE);
    }

    public void makeupOtherDateRequested(Long teacherId, Long tutoringId, String studentName) {
        send(teacherId, studentName + " 학부모님이 다른 날짜를 요청했어요", student(tutoringId));
    }

    /***
     * 함수 기능: 결제 승인 알림을 상품별 문구로 보낸다.
     * @param studentName 구독일 때만 쓴다 (승인된 요청에 연결된 과외 저장본의 학생 이름)
     */
    public void paymentApproved(Long teacherId, PaymentProduct product, String studentName) {
        switch (product) {
            case BUNDLE -> send(teacherId, "입금이 확인됐어요 · 소개서 전문이 열렸어요", "/introduction");
            case CURRICULUM_PASS -> send(teacherId, "입금이 확인됐어요 · 학생 정보를 넣고 커리큘럼을 받아 보세요",
                    "/curriculum");
            // 과외 저장본 이어서 만들기는 홈 준비 카드에서 연다.
            case SUBSCRIPTION -> send(teacherId, "구독이 시작됐어요 · " + studentName + " 과외를 마저 만들 수 있어요", HOME);
        }
    }

    // 예: 민준 학생 수업이 끝났어요 · 잊기 전에 3회차를 기록해 두세요
    public void recordReminder(Long teacherId, String studentName, int noInCycle) {
        send(teacherId, studentName + " 학생 수업이 끝났어요 · 잊기 전에 " + noInCycle + "회차를 기록해 두세요",
                SCHEDULE);
    }

    // 예: 민준 이번 8회차 교육비가 아직 확인되지 않았어요. 청구당 1회라 실제로 갔는지(true)를 돌려준다.
    public boolean unpaidReminder(Long teacherId, String studentName, String invoiceName) {
        return send(teacherId, studentName + " " + invoiceName
                + " 교육비가 아직 확인되지 않았어요 · 수입 탭에서 카톡으로 다시 안내할 수 있어요", INCOME);
    }

    // 가안 문구 (Figma S22에 없음, 기획 확인 필요)
    public void reportUnsent(Long teacherId, Long reportId, String studentName) {
        send(teacherId, studentName + " 정산 리포트를 아직 보내지 않았어요 · 리포트 탭에서 보낼 수 있어요",
                "/report/" + reportId);
    }

    private boolean send(Long teacherId, String body, String url) {
        // TeacherProfile.id는 @MapsId로 users.id와 같다.
        return pushSendService.send(teacherId, TITLE, body, url);
    }

    private static String student(Long tutoringId) {
        return "/student/" + tutoringId;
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
