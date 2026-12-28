package com.sudam.domain.intro.dto.request;

import com.fasterxml.jackson.annotation.JsonAlias;
import com.fasterxml.jackson.annotation.JsonFormat;
import com.sudam.domain.intro.dto.IntroInputs;
import com.sudam.domain.intro.enums.IntroCurrentStatus;
import com.sudam.domain.intro.enums.IntroExperience;
import com.sudam.domain.intro.enums.IntroFitStudent;
import com.sudam.domain.intro.enums.IntroStrength;
import com.sudam.domain.intro.enums.IntroStyle;
import com.sudam.domain.intro.enums.IntroTargetLevel;
import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

/**
 * 소개서 정보 입력 (11.2.1). 필수 7개: 학교 · 전공, 현재 상황, 가르칠 학생, 잘 맞는 학생, 가르쳐 본 경험,
 * 내 강점(1~2개, 기타도 1개로 셈), 수업 스타일. 성과 · 내 경험 한 줄만 선택이다.
 * 가르칠 학생은 1개 이상, 잘 맞는 학생은 1~3개다. 하나만 고르던 때의 단일 필드(targetLevel · fitStudent)도 프론트가 옮길 때까지 받는다.
 */
public record IntroInputRequest(

        @NotBlank(message = "학교 · 전공을 입력해 주세요.")
        @Size(max = 24, message = "학교 · 전공은 24자까지 쓸 수 있어요.")
        String schoolMajor,

        @Valid @NotNull(message = "현재 상황을 골라 주세요.")
        IntroChoiceRequest<IntroCurrentStatus> currentStatus,

        @NotEmpty(message = "가르칠 학생을 골라 주세요.")
        @JsonAlias("targetLevel")
        @JsonFormat(with = JsonFormat.Feature.ACCEPT_SINGLE_VALUE_AS_ARRAY)
        List<@Valid @NotNull(message = "가르칠 학생을 골라 주세요.") IntroChoiceRequest<IntroTargetLevel>> targetLevels,

        @NotNull(message = "잘 맞는 학생을 골라 주세요.")
        @Size(min = 1, max = 3, message = "잘 맞는 학생은 1~3개 골라 주세요.")
        @JsonAlias("fitStudent")
        @JsonFormat(with = JsonFormat.Feature.ACCEPT_SINGLE_VALUE_AS_ARRAY)
        List<@Valid @NotNull(message = "잘 맞는 학생을 골라 주세요.") IntroChoiceRequest<IntroFitStudent>> fitStudents,

        @Valid @NotNull(message = "가르쳐 본 경험을 골라 주세요.")
        IntroChoiceRequest<IntroExperience> experience,

        @NotNull(message = "내 강점을 골라 주세요.")
        @Size(min = 1, max = 2, message = "내 강점은 1~2개 골라 주세요.")
        List<@Valid @NotNull(message = "내 강점을 골라 주세요.") IntroChoiceRequest<IntroStrength>> strengths,

        @Valid @NotNull(message = "수업 스타일을 골라 주세요.")
        IntroChoiceRequest<IntroStyle> style,

        @Size(max = 80, message = "성과 · 내 경험 한 줄은 80자까지 쓸 수 있어요.")
        String achievementLine
) {

    @AssertTrue(message = "같은 강점을 두 번 고를 수 없어요.")
    public boolean isStrengthsDistinct() {
        return IntroChoiceRequest.isDistinct(strengths);
    }

    @AssertTrue(message = "같은 항목을 두 번 고를 수 없어요.")
    public boolean isTargetLevelsDistinct() {
        return IntroChoiceRequest.isDistinct(targetLevels);
    }

    @AssertTrue(message = "같은 항목을 두 번 고를 수 없어요.")
    public boolean isFitStudentsDistinct() {
        return IntroChoiceRequest.isDistinct(fitStudents);
    }

    public String normalizedSchoolMajor() {
        return schoolMajor.strip();
    }

    // 공백만 쓴 한 줄은 쓰지 않은 것으로 본다.
    public String normalizedAchievementLine() {
        return achievementLine == null || achievementLine.isBlank() ? null : achievementLine.strip();
    }

    public IntroInputs toInputs() {
        return new IntroInputs(
                currentStatus.toChoice(),
                targetLevels.stream().map(IntroChoiceRequest::toChoice).toList(),
                fitStudents.stream().map(IntroChoiceRequest::toChoice).toList(),
                experience.toChoice(),
                strengths.stream().map(IntroChoiceRequest::toChoice).toList(),
                style.toChoice());
    }
}
