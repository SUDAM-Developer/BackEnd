package com.sudam.domain.intro.dto;

import com.sudam.domain.intro.enums.IntroCurrentStatus;
import com.sudam.domain.intro.enums.IntroExperience;
import com.sudam.domain.intro.enums.IntroFitStudent;
import com.sudam.domain.intro.enums.IntroStrength;
import com.sudam.domain.intro.enums.IntroStyle;
import com.sudam.domain.intro.enums.IntroTargetLevel;

import java.util.List;

/**
 * teacher_intros.inputs JSON (칩 입력 6그룹). 검증 · 정규화를 마친 값만 담는다.
 */
public record IntroInputs(
        IntroChoice<IntroCurrentStatus> currentStatus,
        IntroChoice<IntroTargetLevel> targetLevel,
        IntroChoice<IntroFitStudent> fitStudent,
        IntroChoice<IntroExperience> experience,
        List<IntroChoice<IntroStrength>> strengths,
        IntroChoice<IntroStyle> style
) {
}
