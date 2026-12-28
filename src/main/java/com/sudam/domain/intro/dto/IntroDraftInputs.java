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
 * teacher_intro_input_drafts.inputs JSON (작성 중인 입력). 고르지 않은 칸은 null(여러 개 고르는 칸은 빈 목록)이고,
 * [기타]를 고르고 내용을 아직 쓰지 않은 상태도 그대로 담는다.
 * 하나만 고르던 때(#231 전)의 단일 값(targetLevel · fitStudent)도 하나짜리 목록으로 읽는다.
 */
public record IntroDraftInputs(
        String schoolMajor,
        IntroChoice<IntroCurrentStatus> currentStatus,
        @JsonAlias("targetLevel")
        @JsonFormat(with = JsonFormat.Feature.ACCEPT_SINGLE_VALUE_AS_ARRAY)
        List<IntroChoice<IntroTargetLevel>> targetLevels,
        @JsonAlias("fitStudent")
        @JsonFormat(with = JsonFormat.Feature.ACCEPT_SINGLE_VALUE_AS_ARRAY)
        List<IntroChoice<IntroFitStudent>> fitStudents,
        IntroChoice<IntroExperience> experience,
        List<IntroChoice<IntroStrength>> strengths,
        IntroChoice<IntroStyle> style,
        String achievementLine
) {

    public IntroDraftInputs {
        targetLevels = targetLevels == null ? List.of() : List.copyOf(targetLevels);
        fitStudents = fitStudents == null ? List.of() : List.copyOf(fitStudents);
    }
}
