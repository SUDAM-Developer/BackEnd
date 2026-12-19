package com.sudam.domain.report.dto.response;

import com.sudam.domain.report.entity.SettlementReport;
import com.sudam.domain.report.enums.ReportStatus;
import lombok.Builder;

import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.List;

// 정산 리포트 목록(발송 현황)
public record ReportDeliveryListResponse(
        List<Item> items // 리포트 목록 (최근에 만든 순)
) {
    @Builder
    public record Item(
            Long reportId, // 정산 리포트 ID
            Long tutoringId, // 과외 ID
            String studentName, // 학생 이름
            YearMonth settlementMonth, // 정산 월 (yyyy-MM). 사이클 첫 인정 회차의 월, 인정 회차가 없으면 사이클 시작월
            ReportResponse.Period period, // 사이클 기간 (첫 ~ 마지막 인정 회차 날짜). 인정 회차가 없으면 null
            ReportStatus status, // GENERATED / SENT
            LocalDateTime sentAt, // 첫 발송 확인 시각. 보내지 않았으면 null
            LocalDateTime viewedAt, // 첫 열람 시각 (참여자 중 먼저 연 시각). 열람 기록이 없으면 null
            LocalDateTime createdAt // 리포트를 만든 시각 (정산 시각)
    ) {
        public static Item of(SettlementReport report, YearMonth settlementMonth, ReportResponse.Period period,
                              LocalDateTime viewedAt) {
            return Item.builder()
                    .reportId(report.getId())
                    .tutoringId(report.getTutoring().getId())
                    .studentName(report.getTutoring().getStudentName())
                    .settlementMonth(settlementMonth)
                    .period(period)
                    .status(report.getStatus())
                    .sentAt(report.getSentAt())
                    .viewedAt(viewedAt)
                    .createdAt(report.getCreatedAt())
                    .build();
        }
    }
}
