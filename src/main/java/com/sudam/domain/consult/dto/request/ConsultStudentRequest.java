package com.sudam.domain.consult.dto.request;

import com.fasterxml.jackson.annotation.JsonAlias;
import com.fasterxml.jackson.annotation.JsonFormat;
import com.sudam.domain.consult.enums.ConsultGoal;
import com.sudam.domain.consult.enums.CurrentLevel;
import com.sudam.domain.consult.enums.FrequencyChoice;
import com.sudam.domain.consult.enums.PeriodChoice;
import com.sudam.domain.intro.dto.request.IntroChoiceRequest;
import com.sudam.domain.user.enums.Subject;
import com.sudam.global.validation.NoEmoji;
import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

/**
 * 상담 학생 정보 (11.3.1 T-26). 저장 · 수정 본문이 같다 (수정은 전체 덮어쓰기).
 * 필수 7개: 이름 · 학년 · 과목 · 성적 · 목표 · 기간 · 횟수. 칩 그룹의 [기타]는 입력칸이 채워져야 선택으로 본다.
 *
 * @param goals      목표 1개 이상, 고른 순서. 하나만 고르던 때의 단일 필드(goal)도 프론트가 옮길 때까지 받는다
 * @param tutoringId 이미 과외 중인 학생이면 그 과외 (7.2.3). 저장할 때만 쓰고 수정에서는 무시한다
 */
public record ConsultStudentRequest(

        @NotBlank(message = "학생 이름을 입력해 주세요.")
        @Size(max = 10, message = "학생 이름은 10자까지 쓸 수 있어요.")
        @NoEmoji(message = "학생 이름에는 이모지를 쓸 수 없어요.")
        String studentName,

        // 6~12 = 초6~고3, 0 = 기타
        @NotNull(message = "학년을 골라 주세요.")
        Integer gradeLevel,

        @Size(max = 20, message = "직접 입력은 20자까지 쓸 수 있어요.")
        String gradeOther,

        @NotNull(message = "과목을 골라 주세요.")
        Subject subject,

        @Size(max = 20, message = "직접 입력은 20자까지 쓸 수 있어요.")
        String subjectOther,

        @Valid @NotNull(message = "현재 성적을 골라 주세요.")
        IntroChoiceRequest<CurrentLevel> currentLevel,

        @NotEmpty(message = "목표를 골라 주세요.")
        @JsonAlias("goal")
        @JsonFormat(with = JsonFormat.Feature.ACCEPT_SINGLE_VALUE_AS_ARRAY)
        List<@Valid @NotNull(message = "목표를 골라 주세요.") IntroChoiceRequest<ConsultGoal>> goals,

        @Size(max = 50, message = "다가오는 시험은 50자까지 쓸 수 있어요.")
        String upcomingExam,

        @Valid @NotNull(message = "기간을 골라 주세요.")
        IntroChoiceRequest<PeriodChoice> period,

        @Valid @NotNull(message = "수업 횟수를 골라 주세요.")
        IntroChoiceRequest<FrequencyChoice> frequency,

        @Size(max = 2000, message = "상담 메모는 2,000자까지 쓸 수 있어요.")
        String consultMemo,

        Long tutoringId
) {

    private static final int OTHER_GRADE = 0;
    private static final int MIN_GRADE = 6;
    private static final int MAX_GRADE = 12;

    // 학년 칩은 초6~고3과 기타뿐이다.
    @AssertTrue(message = "학년을 확인해 주세요.")
    public boolean isGradeLevelValid() {
        return gradeLevel == null || gradeLevel == OTHER_GRADE
                || (gradeLevel >= MIN_GRADE && gradeLevel <= MAX_GRADE);
    }

    @AssertTrue(message = "기타를 고르면 학년을 입력해 주세요.")
    public boolean isGradeOtherFilled() {
        return gradeLevel == null || gradeLevel != OTHER_GRADE || hasText(gradeOther);
    }

    @AssertTrue(message = "기타를 고르면 과목을 입력해 주세요.")
    public boolean isSubjectOtherFilled() {
        return subject != Subject.OTHER || hasText(subjectOther);
    }

    @AssertTrue(message = "같은 목표를 두 번 고를 수 없어요.")
    public boolean isGoalsDistinct() {
        return IntroChoiceRequest.isDistinct(goals);
    }

    private static boolean hasText(String value) {
        return value != null && !value.isBlank();
    }
}
