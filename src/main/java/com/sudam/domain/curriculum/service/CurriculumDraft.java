package com.sudam.domain.curriculum.service;

import java.util.List;

/**
 * AI 응답에서 꺼낸 값 ({@link CurriculumDraftParser}). 길이는 컬럼에 맞게 잘라 둔다.
 *
 * @param stages         단계 수만큼 (규칙의 단계 순서)
 * @param mainTextbooks  주교재 후보 2개 (모자라면 기본표로 채움)
 * @param subTextbook    부교재
 */
public record CurriculumDraft(List<Stage> stages, List<String> mainTextbooks, String subTextbook) {

    public CurriculumDraft {
        stages = List.copyOf(stages);
        mainTextbooks = List.copyOf(mainTextbooks);
    }

    public record Stage(String name, String content, String progressText) {
    }
}
