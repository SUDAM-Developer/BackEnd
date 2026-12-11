package com.sudam.domain.report.dto.response;

import com.sudam.domain.invoice.dto.response.ReportInvoiceResponse;
import com.sudam.domain.report.entity.SettlementReport;
import lombok.Builder;

import java.time.LocalDateTime;

// 학부모가 링크로 여는 정산 리포트.
@Builder
public record ParentReportResponse(
        ReportResponse report,         // 요약 · 기간 · 진도 · 이해도 수준 (GET /reports/{reportId}와 같은 형식, parents는 빈 목록)
        String comment,                // 선생님이 확인하고 보낸 코멘트
        ReportInvoiceResponse invoice, // 함께 보낸 교육비 안내 (GET /reports/{reportId}/invoice와 같은 형식, 계좌는 끝 4자리). 함께 보낸 청구가 없거나 취소됐으면 null
        String teacherName,            // 선생님 이름
        LocalDateTime sentAt           // 보낸 시각
) {

    public static ParentReportResponse of(ReportResponse summary, SettlementReport report,
                                          ReportInvoiceResponse invoice) {
        return ParentReportResponse.builder()
                .report(summary)
                .comment(report.getComment())
                .invoice(invoice)
                .teacherName(report.getTutoring().getTeacher().getName())
                .sentAt(report.getSentAt())
                .build();
    }
}
