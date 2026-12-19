package com.sudam.domain.report.entity;

/**
 * AI가 부드럽게 바꾼 문장 한 쌍 (settlement_reports.ai_softened_sentences의 원소). 선생님만 본다.
 */
public record SoftenedSentence(
        String original, // 관찰 메모의 해당 부분
        String softened  // 그 부분에서 나온 초안 문장
) {
}
