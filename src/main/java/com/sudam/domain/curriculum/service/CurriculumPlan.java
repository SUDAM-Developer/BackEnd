package com.sudam.domain.curriculum.service;

import com.sudam.domain.curriculum.dto.CurriculumSuggestion;
import com.sudam.domain.curriculum.dto.LessonPart;
import com.sudam.domain.tutoring.enums.ProgressUnit;

import java.util.List;

/**
 * 규칙으로 계산한 커리큘럼 뼈대 ({@link CurriculumRule}). AI는 단계 이름 · 내용 · 교재만 다듬는다.
 *
 * @param stages           단계별 주 범위와 기본 틀(이름 · 내용). AI가 실패하지 않는 한 이름 · 내용은 AI 값으로 바뀐다
 * @param defaultTextbooks 교재 기본표 (주교재 후보 2 · 부교재 1). AI가 주지 않은 칸을 채운다
 */
public record CurriculumPlan(
        String goalLine,
        int totalWeeks,
        int lessonsPerWeek,
        int minutesPerLesson,
        List<StagePlan> stages,
        List<LessonPart> lessonStructure,
        CurriculumSuggestion suggestion,
        List<String> memoReflections,
        Textbooks defaultTextbooks,
        ProgressUnit progressUnit
) {

    public CurriculumPlan {
        stages = List.copyOf(stages);
        lessonStructure = List.copyOf(lessonStructure);
        memoReflections = List.copyOf(memoReflections);
    }

    public int totalLessons() {
        return totalWeeks * lessonsPerWeek;
    }

    /**
     * @param sortOrder   1부터
     * @param startWeek   시작 주 (1부터)
     * @param weeks       단계 길이
     * @param periodLabel '1~2주' · '3주'
     * @param name        기본 단계 이름 (목표별 틀)
     * @param content     기본 단계 내용
     */
    public record StagePlan(int sortOrder, int startWeek, int weeks, String periodLabel, String name, String content) {
    }

    /** 주교재 후보 2개(첫 번째를 고른 상태로 시작)와 부교재 1개. */
    public record Textbooks(List<String> mainCandidates, String sub) {

        public Textbooks {
            mainCandidates = List.copyOf(mainCandidates);
        }
    }
}
