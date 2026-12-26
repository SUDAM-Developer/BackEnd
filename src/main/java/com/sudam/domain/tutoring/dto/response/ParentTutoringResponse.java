package com.sudam.domain.tutoring.dto.response;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.sudam.domain.curriculum.entity.Curriculum;
import com.sudam.domain.curriculum.entity.CurriculumStage;
import com.sudam.domain.curriculum.entity.CurriculumTextbook;
import com.sudam.domain.curriculum.enums.CurriculumTextbookRole;
import com.sudam.domain.schedule.enums.EventCategory;
import com.sudam.domain.tutoring.entity.Textbook;
import com.sudam.domain.tutoring.entity.Tutoring;
import com.sudam.domain.tutoring.entity.TutoringSchedule;
import com.sudam.domain.tutoring.enums.PaymentTiming;
import com.sudam.domain.tutoring.enums.TutoringStatus;
import com.sudam.domain.tutoring.enums.UpcomingType;
import lombok.Builder;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;

// 학부모 초대 링크로 여는 수업 계획서 · 과외 안내 (L-07). 교육비 금액 · 계좌 · 연락처 · 상담 메모는 넣지 않는다 (피그마 L-07 설명).
@Builder
public record ParentTutoringResponse(
        TutoringStatus tutoringStatus,  // ACTIVE / ENDED. 종료 과외도 링크 만료(종료 + 30일) 전까지 열린다
        Header header,                  // 선생님 이름 · 과목 · 학생 이름
        Plan plan,                      // 수업 계획서 (9.2.5). 커리큘럼으로 만든 과외가 아니면 null → '과외 안내'만 보인다
        Info info,                      // 수업 · 정산 안내
        List<Upcoming> upcoming,        // 다가오는 수업 0~1건 + 공유 일정. 날짜 순, 없으면 빈 배열
        HomeworkConsent homeworkConsent // 숙제 알림 동의 칸 표시 여부 · 현재 상태
) {

    @Builder
    public record Header(
            String teacherName, // 선생님 이름
            String subjects,    // 과목 표시 이름 ('영어 · 수학')
            String studentName  // 학생 이름
    ) {

        public static Header from(Tutoring tutoring) {
            return Header.builder()
                    .teacherName(tutoring.getTeacher().getName())
                    .subjects(tutoring.subjectNames())
                    .studentName(tutoring.getStudentName())
                    .build();
        }
    }

    // 수업 계획서 (L-07, 9.2.5). 상담 메모(원문 · 반영 문구) · 교육비는 넣지 않는다 (피그마 L-07 설명).
    @Builder
    public record Plan(
            String periodLabel,          // '3개월'
            String frequencyLabel,       // '주 2회'
            int totalLessons,            // 모두 N회 (총 주 수 × 주당 횟수)
            String goalLine,             // '중위권 → 12월 기말고사 내신 대비'
            PlanTextbooks textbooks,     // 고른 주교재 · 부교재
            List<PlanStage> stages,      // 단계별 계획 (순서대로)
            String teacherIntro,         // 소개서 '한 줄 소개'. 소개서 전문이 열린(결제 승인) 선생님만, 아니면 null
            LocalDateTime editedAt       // 학부모가 볼 수 있게 된 뒤 선생님이 계획을 고친 시각 → '선생님이 계획을 수정했어요'. 없으면 null
    ) {

        public static Plan of(Curriculum curriculum, String teacherIntro, LocalDateTime editedAt) {
            return Plan.builder()
                    .periodLabel(curriculum.getConsultStudent().getPeriodLabel())
                    .frequencyLabel(curriculum.getConsultStudent().getFrequencyLabel())
                    .totalLessons(curriculum.getTotalWeeks() * curriculum.getLessonsPerWeek())
                    .goalLine(curriculum.getGoal())
                    .textbooks(PlanTextbooks.from(curriculum))
                    .stages(curriculum.getStages().stream().map(PlanStage::from).toList())
                    .teacherIntro(teacherIntro)
                    .editedAt(editedAt)
                    .build();
        }
    }

    public record PlanTextbooks(
            String main, // 고른 주교재 이름. 없으면 null
            String sub   // 부교재 이름. 없으면 null
    ) {

        public static PlanTextbooks from(Curriculum curriculum) {
            String main = curriculum.getTextbooks().stream()
                    .filter(textbook -> textbook.getRole() == CurriculumTextbookRole.MAIN_CANDIDATE && textbook.isSelected())
                    .map(CurriculumTextbook::getName)
                    .findFirst().orElse(null);
            String sub = curriculum.getTextbooks().stream()
                    .filter(textbook -> textbook.getRole() == CurriculumTextbookRole.SUB)
                    .map(CurriculumTextbook::getName)
                    .findFirst().orElse(null);
            return new PlanTextbooks(main, sub);
        }
    }

    // '1단계 · 1~2주 · 진단과 개념 · 진단 테스트로 약한 단원 찾기, …'
    public record PlanStage(
            int sortOrder,      // 단계 순서 (1부터)
            String periodLabel, // '1~2주'
            String name,        // 단계 이름
            String content      // 단계 내용
    ) {

        public static PlanStage from(CurriculumStage stage) {
            return new PlanStage(stage.getSortOrder(), stage.getPeriodLabel(), stage.getName(), stage.getContent());
        }
    }

    public record Info(
            List<Schedule> schedules,     // 오늘 적용 중인 정규 일정, 요일 → 시작 시각순
            List<TextbookItem> textbooks, // 사용 중인 교재 (등록 순, 사용 종료 제외)
            int settlementSessionCount,   // 진행 중 사이클의 정산 회차
            PaymentTiming paymentTiming   // PREPAID(선불) · POSTPAID(후불)
    ) {
    }

    public record Schedule(
            int dayOfWeek,      // 1(월)~7(일)
            @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "HH:mm")
            LocalTime startTime, // 시작 시각 (HH:mm)
            @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "HH:mm")
            LocalTime endTime    // 종료 시각 (HH:mm)
    ) {

        public static Schedule from(TutoringSchedule schedule) {
            return new Schedule(schedule.getDayOfWeek(), schedule.getStartTime(), schedule.getEndTime());
        }
    }

    public record TextbookItem(
            String name // 교재 이름
    ) {

        public static TextbookItem from(Textbook textbook) {
            return new TextbookItem(textbook.getName());
        }
    }

    // 수업은 startTime이 있고 category가 null, 공유 일정(SHARED_EVENT)은 startTime이 null이고 category가 있다.
    public record Upcoming(
            UpcomingType type,       // FIRST_LESSON · NEXT_LESSON · SHARED_EVENT
            LocalDate date,          // 날짜
            @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "HH:mm")
            LocalTime startTime,     // 수업 시작 시각 (HH:mm). 공유 일정이면 null
            EventCategory category   // 공유 일정 종류. 수업이면 null
    ) {

        public Upcoming(UpcomingType type, LocalDate date, LocalTime startTime) {
            this(type, date, startTime, null);
        }

        public static Upcoming sharedEvent(LocalDate date, EventCategory category) {
            return new Upcoming(UpcomingType.SHARED_EVENT, date, null, category);
        }
    }

    @Builder
    public record HomeworkConsent(
            boolean visible, // 숙제 알림 동의 칸을 보일지 (현재 학년 초1~중2 · 학년 기타 + 번호 있는 학생)
            boolean agreed   // 보호자가 동의했는지
    ) {
    }
}
