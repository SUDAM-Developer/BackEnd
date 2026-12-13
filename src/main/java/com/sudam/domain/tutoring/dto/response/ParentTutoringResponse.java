package com.sudam.domain.tutoring.dto.response;

import com.sudam.domain.tutoring.enums.PaymentTiming;
import com.sudam.domain.tutoring.enums.TutoringStatus;
import com.sudam.domain.tutoring.enums.UpcomingType;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

/**
 * 학부모 초대 링크로 여는 수업 계획서 · 과외 안내 (L-07).
 * 교육비 금액 · 계좌 · 연락처 · 상담 메모는 넣지 않는다 (피그마 L-07 설명).
 *
 * @param tutoringStatus  ACTIVE / ENDED. 종료 과외도 링크 만료(종료 + 30일) 전까지 열린다
 * @param header          선생님 이름 · 과목 · 학생 이름
 * @param plan            커리큘럼 · 선생님 소개. 4단계 전까지 항상 null
 * @param info            수업 · 정산 안내
 * @param upcoming        다가오는 수업. 없으면 빈 배열
 * @param homeworkConsent 숙제 알림 동의 칸 표시 여부 · 현재 상태
 */
public record ParentTutoringResponse(
        TutoringStatus tutoringStatus,
        Header header,
        Object plan,
        Info info,
        List<Upcoming> upcoming,
        HomeworkConsent homeworkConsent
) {

    public record Header(String teacherName, String subjects, String studentName) {
    }

    public record Info(List<Schedule> schedules, List<TextbookItem> textbooks, int settlementSessionCount,
                       PaymentTiming paymentTiming) {
    }

    // dayOfWeek: 1(월)~7(일)
    public record Schedule(int dayOfWeek, LocalTime startTime, LocalTime endTime) {
    }

    public record TextbookItem(String name) {
    }

    public record Upcoming(UpcomingType type, LocalDate date, LocalTime startTime) {
    }

    public record HomeworkConsent(boolean visible, boolean agreed) {
    }
}
