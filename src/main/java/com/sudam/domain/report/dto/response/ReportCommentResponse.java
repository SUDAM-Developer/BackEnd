package com.sudam.domain.report.dto.response;

import com.sudam.domain.report.entity.SettlementReport;
import com.sudam.domain.report.entity.SoftenedSentence;
import com.sudam.domain.report.enums.AiStatus;
import com.sudam.domain.report.enums.CommentSource;

import java.util.List;

/**
 * 정산 리포트 코멘트 응답 (조회 · 저장 공통).
 */
public record ReportCommentResponse(
        String comment,                            // 코멘트. 생성 전 · 실패이고 선생님이 쓴 적 없으면 null
        CommentSource commentSource,               // 'AI 초안' 배지. 코멘트가 없으면 null
        boolean reviewed,                          // 선생님이 확인했는지. false면 발송할 수 없다
        AiStatus aiStatus,                         // PENDING · DONE · FAILED · SKIPPED. 1분 지난 PENDING은 FAILED
        List<SoftenedSentence> softenedSentences,  // AI가 부드럽게 바꾼 문장. 선생님만 본다. 없으면 []
        int memoCount,                             // 사이클 기록의 관찰 메모 수. 0이면 '짧은 초안 + 안내'
        boolean recordChanged                      // true면 '기록이 바뀌었어요' + [초안 다시 만들기]
) {

    public static ReportCommentResponse of(SettlementReport report, AiStatus aiStatus,
                                           int memoCount, boolean recordChanged) {
        List<SoftenedSentence> softened = report.getAiSoftenedSentences() == null
                ? List.of() : List.copyOf(report.getAiSoftenedSentences());
        return new ReportCommentResponse(report.getComment(), report.getCommentSource(),
                report.isCommentReviewed(), aiStatus, softened, memoCount, recordChanged);
    }
}
