package com.sudam.domain.intro.dto;

import com.sudam.domain.intro.enums.IntroCurrentStatus;
import com.sudam.domain.intro.enums.IntroExperience;
import com.sudam.domain.intro.enums.IntroFitStudent;
import com.sudam.domain.intro.enums.IntroStrength;
import com.sudam.domain.intro.enums.IntroStyle;
import com.sudam.domain.intro.enums.IntroTargetLevel;

import java.util.List;

/**
 * teacher_intro_input_drafts.inputs JSON (작성 중인 입력). 고르지 않은 칸은 null이고,
 * [기타]를 고르고 내용을 아직 쓰지 않은 상태도 그대로 담는다.
 */
public record IntroDraftInputs(
        String schoolMajor,
        IntroChoice<IntroCurrentStatus> currentStatus,
        IntroChoice<IntroTargetLevel> targetLevel,
        IntroChoice<IntroFitStudent> fitStudent,
        IntroChoice<IntroExperience> experience,
        List<IntroChoice<IntroStrength>> strengths,
        IntroChoice<IntroStyle> style,
        String achievementLine
) {
}
