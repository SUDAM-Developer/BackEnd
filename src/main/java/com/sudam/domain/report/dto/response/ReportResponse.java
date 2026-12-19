package com.sudam.domain.report.dto.response;

import com.sudam.domain.participant.dto.response.ParentResponse;
import com.sudam.domain.report.entity.SettlementReport;
import com.sudam.domain.report.entity.SettlementReportProgress;
import com.sudam.domain.report.enums.ReportStatus;
import com.sudam.domain.report.enums.ReportTextbookStatus;
import lombok.Builder;

import java.time.LocalDate;
import java.util.List;

// 정산 리포트 조회 응답. 리포트의 네 영역 중 요약(stats) · 진도(progress)만 담는다
@Builder
public record ReportResponse(
        Long reportId, // 정산 리포트 ID
        ReportStatus status, // 리포트 상태. 발송 확인 전 GENERATED, 후 SENT
        String studentName, // 학생 이름
        Period period, // 사이클 기간 (첫 인정 회차 ~ 마지막 인정 회차 날짜)
        Stats stats, // 회차 · 숙제 · 이해도 요약
        List<Progress> progress, // 교재별 진도 표 (표시 순서대로)
        // 같은 이름의 응답 레코드(Understanding)와 겹쳐 enum은 전체 이름으로 쓴다.
        com.sudam.domain.record.enums.Understanding understandingLevel, // 이해도 수준 (상 3 · 중 2 · 하 1점 가중평균: 2.5 이상 HIGH, 1.5 이상 MEDIUM, 그 아래 LOW). 기록이 없으면 null
        List<ParentResponse> parents // 카톡 공유를 받을 수 있는 학부모 (공유 정보 생성의 participantId). 학부모 링크 화면에서는 비어 있다
) {
    @Builder
    public record Period(
            LocalDate startDate, // 사이클 첫 인정 회차 날짜
            LocalDate endDate // 사이클 마지막 인정 회차 날짜
    ) {
    }

    @Builder
    public record Stats(
            int completedCount, // 진행한 인정 회차 수
            int targetCount, // 정산 회차
            int canceledCount, // 사이클 기간 안의 휴강 수
            Integer homeworkRate, // 숙제 수행률 %. 지난 숙제 결과가 하나도 없으면 null
            Integer prevHomeworkRate, // 직전 사이클 리포트의 수행률. 없으면 null
            Understanding understanding // 이해도 상 · 중 · 하 횟수
    ) {
    }

    @Builder
    public record Understanding(
            int high, // 이해도 상 횟수
            int medium, // 이해도 중 횟수
            int low // 이해도 하 횟수
    ) {
    }

    @Builder
    public record Progress(
            String textbookName, // 교재 이름 (리포트 생성 시점)
            String startLabel, // 이 사이클의 첫 진도 (예: "Unit 12")
            String endLabel, // 이 사이클의 마지막 진도
            ReportTextbookStatus textbookStatus // 기간 중 교재 추가 · 사용 종료 표기. 지금은 항상 ACTIVE
    ) {
    }

    /***
     * 함수 기능: 리포트 · 진도 행 · 사이클 기간으로 조회 응답을 만든다.
     * @param report 리포트 (과외를 함께 조회한 것)
     * @param progress 진도 행 (표시 순서대로)
     * @param period 사이클 기간 (첫 ~ 마지막 인정 회차 날짜)
     * @param parents 카톡 공유를 받을 수 있는 학부모
     * @return 조회 응답
     */
    public static ReportResponse of(SettlementReport report, List<SettlementReportProgress> progress,
                                    Period period, List<ParentResponse> parents) {
        return ReportResponse.builder()
                .reportId(report.getId())
                .status(report.getStatus())
                .studentName(report.getTutoring().getStudentName())
                .period(period)
                .stats(statsOf(report))
                .progress(progress.stream().map(ReportResponse::progressOf).toList())
                .understandingLevel(report.understandingLevel().orElse(null))
                .parents(List.copyOf(parents))
                .build();
    }

    private static Stats statsOf(SettlementReport report) {
        return Stats.builder()
                .completedCount(report.getCompletedCount())
                .targetCount(report.getTargetCount())
                .canceledCount(report.getCanceledCount())
                .homeworkRate(report.getHomeworkRate())
                .prevHomeworkRate(report.getPrevHomeworkRate())
                .understanding(Understanding.builder()
                        .high(report.getUnderstandingHigh())
                        .medium(report.getUnderstandingMedium())
                        .low(report.getUnderstandingLow())
                        .build())
                .build();
    }

    private static Progress progressOf(SettlementReportProgress row) {
        return Progress.builder()
                .textbookName(row.getTextbookName())
                .startLabel(row.getStartLabel())
                .endLabel(row.getEndLabel())
                .textbookStatus(row.getTextbookStatus())
                .build();
    }
}
