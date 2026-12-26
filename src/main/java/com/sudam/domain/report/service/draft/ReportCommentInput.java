package com.sudam.domain.report.service.draft;

import com.sudam.domain.record.entity.SessionRecord;
import com.sudam.domain.record.enums.HomeworkResult;
import com.sudam.domain.record.enums.Understanding;
import com.sudam.domain.report.entity.SettlementReportProgress;
import lombok.Builder;

import java.time.LocalDate;
import java.util.List;

// 리포트 코멘트 생성 재료. 같은 타입 필드가 나란히 있어 순서를 바꿔 넣지 않도록 빌더로 만든다
@Builder
public record ReportCommentInput(
        String studentName,               // 메모 속 이름을 가리는 데만 쓴다. 프롬프트에 넣지 않는다
        String subjectName,               // 과목 (예: 영어)
        int completedCount,               // 수업 횟수
        int targetCount,                  // 정산 단위 회차
        int canceledCount,                // 휴강 횟수
        Integer homeworkRate,             // 숙제 수행률 %. 없으면 null
        Integer prevHomeworkRate,         // 직전 숙제 수행률. 없으면 null
        Understanding understandingLevel, // 이해도 평균. 기록이 없으면 null
        List<Lesson> lessons,             // 인정 회차 기록 (날짜 순)
        List<Progress> progress,          // 교재별 진도 (리포트 진도 표)
        String previousComment            // 직전 리포트 코멘트 (말투 참고용). 없으면 null
) {

    // 관찰 메모 0건 + 진도 기록 없음이면 AI를 부르지 않는다 (SKIPPED)
    public boolean hasTooFewRecords() {
        return tooFewRecords(progress.size(), lessons.stream().map(Lesson::memo).toList());
    }

    // 관찰 메모가 하나라도 있는지 (부드럽게 바꾼 문장을 남길지)
    public boolean hasMemo() {
        return lessons.stream().anyMatch(lesson -> lesson.memo() != null && !lesson.memo().isBlank());
    }

    // 정산 리포트를 만들 때(SettlementReportGenerator)도 같은 기준을 쓴다
    public static boolean tooFewRecords(int progressCount, List<String> memos) {
        return progressCount == 0 && memos.stream().allMatch(memo -> memo == null || memo.isBlank());
    }

    public record Lesson(
            LocalDate date,               // 수업 날짜
            Understanding understanding,  // 그 회차 이해도
            HomeworkResult homework,      // 지난 숙제 결과. 없으면 null
            String memo                   // 관찰 메모. 없으면 null
    ) {

        public static Lesson from(SessionRecord record) {
            return new Lesson(record.getSession().getSessionDate(), record.getUnderstanding(),
                    record.getPreviousHomeworkResult(), record.getObservationMemo());
        }
    }

    public record Progress(
            String textbookName,          // 교재 이름
            String startLabel,            // 이번 기간 첫 진도 (예: 2강)
            String endLabel               // 이번 기간 마지막 진도 (예: 5강)
    ) {

        public static Progress from(SettlementReportProgress row) {
            return new Progress(row.getTextbookName(), row.getStartLabel(), row.getEndLabel());
        }
    }
}
