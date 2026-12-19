package com.sudam.domain.report.event;

/**
 * 정산 리포트를 만들고 AI 코멘트 초안이 필요할 때 발행한다.
 * 기록 저장 트랜잭션이 커밋된 뒤에 {@link ReportCommentDraftListener}가 받아 초안을 만든다.
 */
public record SettlementReportCreatedEvent(
        Long reportId  // 방금 만든 리포트 ID
) {
}
