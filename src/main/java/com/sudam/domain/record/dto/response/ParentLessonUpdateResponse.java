package com.sudam.domain.record.dto.response;

import com.sudam.domain.record.entity.SessionProgress;
import com.sudam.domain.record.enums.HomeworkResult;
import com.sudam.domain.record.enums.Understanding;
import com.sudam.domain.tutoring.entity.Textbook;
import com.sudam.domain.tutoring.enums.ProgressUnit;
import lombok.Builder;

import java.time.LocalDate;
import java.util.List;

// 학부모 [수업 근황] 링크 화면 (12/24 디자인 '수업 근황 링크'). 기록한 회차 하나의 근황과 그 전 근황 최근 3회.
@Builder
public record ParentLessonUpdateResponse(
        String studentName,                    // 학생 이름 ('서아의 오늘 수업을 알려드려요')
        String teacherName,                    // 선생님 이름 ('9월 30일 (수) 수업 · 한서윤 선생님')
        LocalDate date,                        // 수업 날짜
        Cycle cycle,                           // 수업 현황 'n/N'
        Understanding understanding,           // 이해도 (HIGH · MEDIUM · LOW)
        HomeworkResult previousHomeworkResult, // 지난 숙제 결과. 기록에 없으면 null
        List<Progress> progress,               // 오늘 진도 (교재 ID 순). [안 함] 교재는 없다
        String nextHomework,                   // 다음 숙제. 없으면 null
        String observationMemo,                // 항상 null. 관찰 메모는 비공개라 보내지 않는다 (#232, 프론트가 칸을 지우면 필드도 지운다)
        List<RecentUpdate> recentUpdates       // 지난 근황: 이 회차 이전 기록 최근 3회, 최신순. 없으면 빈 배열
) {

    @Builder
    public record Cycle(
            int noInCycle,             // 사이클 안 몇 번째 인정 회차인지 ('7/8'의 7)
            int settlementSessionCount // 그 사이클의 정산 회차 ('7/8'의 8)
    ) {
    }

    public record Progress(
            String textbookName,       // 교재 이름
            ProgressUnit progressUnit, // 진도 단위
            String customUnitLabel,    // 직접 정한 단위 이름 ('강'). CUSTOM이 아니면 null
            int endPosition            // 이 회차의 끝 진도 ('5강'의 5)
    ) {

        public static Progress from(SessionProgress progress) {
            Textbook textbook = progress.getTextbook();
            return new Progress(textbook.getName(), textbook.getProgressUnit(), textbook.getCustomUnitLabel(),
                    progress.getEndPosition());
        }
    }

    public record RecentUpdate(
            LocalDate date,         // 지난 수업 날짜
            List<Progress> progress // 그 회차의 교재별 진도 (교재 ID 순)
    ) {
    }
}
