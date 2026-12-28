package com.sudam.domain.intro.dto;

import com.fasterxml.jackson.annotation.JsonAlias;
import com.fasterxml.jackson.annotation.JsonFormat;
import com.sudam.domain.intro.enums.IntroCurrentStatus;
import com.sudam.domain.intro.enums.IntroExperience;
import com.sudam.domain.intro.enums.IntroFitStudent;
import com.sudam.domain.intro.enums.IntroStrength;
import com.sudam.domain.intro.enums.IntroStyle;
import com.sudam.domain.intro.enums.IntroTargetLevel;

import java.util.List;

/**
 * teacher_intros.inputs JSON (칩 입력 6그룹). 검증 · 정규화를 마친 값만 담는다.
 * 가르칠 학생 · 잘 맞는 학생은 하나만 고르던 때(#231 전)의 단일 값(targetLevel · fitStudent)도 하나짜리 목록으로 읽는다.
 */
public record IntroInputs(
        IntroChoice<IntroCurrentStatus> currentStatus,
        @JsonAlias("targetLevel")
        @JsonFormat(with = JsonFormat.Feature.ACCEPT_SINGLE_VALUE_AS_ARRAY)
        List<IntroChoice<IntroTargetLevel>> targetLevels,
        @JsonAlias("fitStudent")
        @JsonFormat(with = JsonFormat.Feature.ACCEPT_SINGLE_VALUE_AS_ARRAY)
        List<IntroChoice<IntroFitStudent>> fitStudents,
        IntroChoice<IntroExperience> experience,
        List<IntroChoice<IntroStrength>> strengths,
        IntroChoice<IntroStyle> style
) {

    public IntroInputs {
        targetLevels = targetLevels == null ? List.of() : List.copyOf(targetLevels);
        fitStudents = fitStudents == null ? List.of() : List.copyOf(fitStudents);
    }
}
