package com.sudam.domain.tutoring.dto.response;

import com.sudam.domain.schedule.enums.EventCategory;
import com.sudam.domain.tutoring.enums.PaymentTiming;
import com.sudam.domain.tutoring.enums.TutoringStatus;
import com.sudam.domain.tutoring.enums.UpcomingType;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;

/**
 * 학부모 초대 링크로 여는 수업 계획서 · 과외 안내 (L-07).
 * 교육비 금액 · 계좌 · 연락처 · 상담 메모는 넣지 않는다 (피그마 L-07 설명).
 *
 * @param tutoringStatus  ACTIVE / ENDED. 종료 과외도 링크 만료(종료 + 30일) 전까지 열린다
 * @param header          선생님 이름 · 과목 · 학생 이름
 * @param plan            수업 계획서 (9.2.5). 커리큘럼으로 만든 과외가 아니면 null → '과외 안내'만 보인다
 * @param info            수업 · 정산 안내
 * @param upcoming        다가오는 수업 0~1건 + 공유 일정. 날짜 순, 없으면 빈 배열
 * @param homeworkConsent 숙제 알림 동의 칸 표시 여부 · 현재 상태
 */
public record ParentTutoringResponse(
        TutoringStatus tutoringStatus,
        Header header,
        Plan plan,
        Info info,
        List<Upcoming> upcoming,
        HomeworkConsent homeworkConsent
) {

    public record Header(String teacherName, String subjects, String studentName) {
    }

    /**
     * 수업 계획서 (L-07, 9.2.5). 상담 메모 원문 · 교육비는 넣지 않는다.
     *
     * @param periodLabel     '3개월'
     * @param frequencyLabel  '주 2회'
     * @param totalLessons    모두 N회
     * @param goalLine        '중위권 → 12월 기말고사 내신 대비'
     * @param memoReflections '상담에서 말씀하신 내용을 이렇게 반영했어요' 목록 (규칙으로 만든 문구, 메모 원문 아님)
     * @param stages          단계별 계획
     * @param teacherIntro    소개서 '한 줄 소개'. 소개서 전문이 열린(결제 승인) 선생님만, 아니면 null
     * @param editedAt        과외를 만든 뒤 선생님이 계획을 고친 시각 → '선생님이 계획을 수정했어요'. 고친 적 없으면 null
     */
    public record Plan(String periodLabel, String frequencyLabel, int totalLessons, String goalLine,
                       List<String> memoReflections, PlanTextbooks textbooks, List<PlanStage> stages,
                       String teacherIntro, LocalDateTime editedAt) {
    }

    // 고른 주교재 · 부교재 이름 (없으면 null)
    public record PlanTextbooks(String main, String sub) {
    }

    // '1단계 · 1~2주 · 진단과 개념 · 진단 테스트로 약한 단원 찾기, …'
    public record PlanStage(int sortOrder, String periodLabel, String name, String content) {
    }

    public record Info(List<Schedule> schedules, List<TextbookItem> textbooks, int settlementSessionCount,
                       PaymentTiming paymentTiming) {
    }

    // dayOfWeek: 1(월)~7(일)
    public record Schedule(int dayOfWeek, LocalTime startTime, LocalTime endTime) {
    }

    public record TextbookItem(String name) {
    }

    // 수업은 startTime이 있고 category가 null, 공유 일정(SHARED_EVENT)은 startTime이 null이고 category가 있다.
    public record Upcoming(UpcomingType type, LocalDate date, LocalTime startTime, EventCategory category) {

        public Upcoming(UpcomingType type, LocalDate date, LocalTime startTime) {
            this(type, date, startTime, null);
        }

        public static Upcoming sharedEvent(LocalDate date, EventCategory category) {
            return new Upcoming(UpcomingType.SHARED_EVENT, date, null, category);
        }
    }

    public record HomeworkConsent(boolean visible, boolean agreed) {
    }
}
