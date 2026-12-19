package com.sudam.domain.report.event;

import com.sudam.domain.report.service.draft.ReportCommentGenerationService;
import lombok.RequiredArgsConstructor;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * 정산 리포트가 커밋되면 AI 코멘트 초안을 만든다.
 * AFTER_COMMIT: 기록 저장이 롤백되면 부르지 않는다. @Async: 기록 저장 응답이 AI(최대 약 25초)를 기다리지 않는다.
 */
@Component
@RequiredArgsConstructor
public class ReportCommentDraftListener {

    private final ReportCommentGenerationService reportCommentGenerationService;

    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onReportCreated(SettlementReportCreatedEvent event) {
        reportCommentGenerationService.generateAfterSettlement(event.reportId());
    }
}
