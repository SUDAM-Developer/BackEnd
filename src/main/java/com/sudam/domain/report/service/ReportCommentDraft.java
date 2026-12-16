package com.sudam.domain.report.service;

import com.sudam.domain.report.entity.SoftenedSentence;

import java.util.List;

// AI가 만든 코멘트 초안과 부드럽게 바꾼 문장.
public record ReportCommentDraft(
        String comment,                           // 코멘트 초안 (1,000자 이하)
        List<SoftenedSentence> softenedSentences  // 관찰 메모 → 초안 문장. 없으면 []
) {
}
