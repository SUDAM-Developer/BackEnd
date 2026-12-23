package com.sudam.domain.curriculum.dto.response;

import com.sudam.domain.curriculum.dto.CurriculumSuggestion;
import com.sudam.domain.curriculum.dto.LessonPart;
import com.sudam.domain.curriculum.enums.CurriculumAiStatus;
import com.sudam.domain.curriculum.enums.CurriculumTextbookRole;
import com.sudam.domain.tutoring.enums.ProgressUnit;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 커리큘럼 화면 (T-27 초안 · 학생 상세에서 보기). 상담 메모 원문은 담지 않는다.
 *
 * @param targetTutoringId 이미 과외 중인 학생용이면 그 과외 (수업 중일 때만). tutoringId가 null이면 [과외 만들기] 대신 연결 버튼을 보인다
 * @param goalLine         '중위권 → 12월 기말고사 내신 대비'
 * @param periodLabel      '3개월' · 기타 입력
 * @param frequencyLabel   '주 2회' · 기타 입력
 * @param totalLessons     모두 N회 = 주 수 × 주 n회
 * @param readOnly         과외로 만들었으면 true. [다시 만들기] · [이 커리큘럼으로 과외 만들기] 대신 [수업 계획서 다시 보내기]
 * @param isAiDraft        'AI 추천' · 'AI 초안' 표시. 선생님이 고치면 false
 * @param contentUpdatedAt 선생님이 마지막으로 고친 시각 (없으면 null)
 */
public record CurriculumResponse(
        Long curriculumId,
        Long consultStudentId,
        Long tutoringId,
        Long targetTutoringId,
        String studentName,
        String gradeLabel,
        String subjectName,
        String goalLine,
        String periodLabel,
        String frequencyLabel,
        int totalWeeks,
        int lessonsPerWeek,
        int minutesPerLesson,
        int totalLessons,
        CurriculumAiStatus aiStatus,
        boolean isAiDraft,
        boolean readOnly,
        ProgressUnit progressUnit,
        List<Textbook> textbooks,
        List<Stage> stages,
        List<LessonPart> lessonStructure,
        CurriculumSuggestion suggestion,
        List<String> memoReflections,
        LocalDateTime generatedAt,
        LocalDateTime contentUpdatedAt
) {

    /** 교재 칩. MAIN_CANDIDATE 중 isSelected가 고른 주교재다. */
    public record Textbook(Long textbookId, String name, CurriculumTextbookRole role, boolean isSelected) {
    }

    /** 기간별 계획 한 단계 ('1~2주 · 진단과 개념 · 진단 테스트로 …'). */
    public record Stage(int sortOrder, String periodLabel, int weeks, String name, String content,
                        String progressText) {
    }
}
