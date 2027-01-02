package com.sudam.domain.share.service.message;

import com.sudam.domain.invoice.repository.InvoiceRepository;
import com.sudam.domain.participant.entity.Participant;
import com.sudam.domain.report.entity.SettlementReport;
import com.sudam.domain.report.exception.ReportException;
import com.sudam.domain.report.exception.code.ReportErrorCode;
import com.sudam.domain.report.repository.SettlementReportRepository;
import com.sudam.domain.share.dto.request.CreateShareRequest;
import com.sudam.domain.share.enums.ShareKind;
import com.sudam.domain.share.enums.ShareSourceType;
import com.sudam.domain.share.service.ShareLinkFactory;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

// 정산 리포트: 코멘트를 확인한 리포트만 보낼 수 있다 (발송 확인과 같은 규칙). 이미 보낸 리포트도 다시 공유할 수 있다.
@Component
@RequiredArgsConstructor
public class ReportShareMessageStrategy implements ShareMessageStrategy {

    private static final String REPORT_BUTTON = "링크로 보기";

    private final SettlementReportRepository settlementReportRepository;
    private final InvoiceRepository invoiceRepository;
    private final ShareRecipientFinder recipientFinder;
    private final ShareLinkFactory shareLinkFactory;

    @Override
    public Set<ShareKind> kinds() {
        return Set.of(ShareKind.SETTLEMENT_REPORT);
    }

    @Override
    public ShareDraft create(Long teacherId, CreateShareRequest request) {
        Long reportId = request.sourceId();
        SettlementReport report = settlementReportRepository.findWithTutoringById(reportId)
                .filter(found -> ShareRecipientFinder.isOwnedBy(found.getTutoring(), teacherId))
                .orElseThrow(() -> new ReportException(ReportErrorCode.REPORT_NOT_FOUND));

        // 코멘트를 확인하지 않았다면 예외 발생
        if (!report.isCommentReviewed()) {
            throw new ReportException(ReportErrorCode.COMMENT_NOT_REVIEWED);
        }

        // 보낼 대상을 찾는다.
        Participant recipient = recipientFinder.find(report.getTutoring(), request.participantId());

        // 예: "수업 8/8회 · 숙제 수행률 88% · 다음 8회차 교육비 360,000원". 숙제 결과 · 함께 보낸 청구가 없으면 그 부분은 뺀다.
        List<String> parts = new ArrayList<>();
        parts.add("수업 " + report.getCompletedCount() + "/" + report.getTargetCount() + "회");
        if (report.getHomeworkRate() != null) {
            parts.add("숙제 수행률 " + report.getHomeworkRate() + "%");
        }
        invoiceRepository.findActiveByReportIdAndTeacherId(reportId, teacherId)
                .ifPresent(invoice -> parts.add(invoice.displayName() + " 교육비 " + ShareMessageStrategy.won(invoice.getAmount())));

        return ShareDraft.builder()
                .recipient(recipient)
                .sourceType(ShareSourceType.REPORT)
                .sourceId(reportId)
                .url(shareLinkFactory.reportUrl(recipient.getLinkToken(), reportId))
                // 회차는 진행한 인정 회차다. 피그마 카드('8회차 정산 리포트')와 링크('8회차 수업을 모두 마무리했어요')가 같은 숫자를 쓰고,
                // 수업 종료로 정산 회차를 다 채우지 못한 리포트도 링크와 어긋나지 않는다 (3차 QA).
                .title(report.getTutoring().getStudentName() + " 학생 " + report.getCompletedCount() + "회차 정산 리포트")
                .description(String.join(SEPARATOR, parts))
                .buttonTitle(REPORT_BUTTON)
                .build();
    }
}
