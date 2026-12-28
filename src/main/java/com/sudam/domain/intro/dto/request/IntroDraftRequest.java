package com.sudam.domain.intro.dto.request;

import com.fasterxml.jackson.annotation.JsonAlias;
import com.fasterxml.jackson.annotation.JsonFormat;
import com.sudam.domain.intro.dto.IntroChoice;
import com.sudam.domain.intro.dto.IntroDraftInputs;
import com.sudam.domain.intro.enums.IntroCurrentStatus;
import com.sudam.domain.intro.enums.IntroExperience;
import com.sudam.domain.intro.enums.IntroFitStudent;
import com.sudam.domain.intro.enums.IntroStrength;
import com.sudam.domain.intro.enums.IntroStyle;
import com.sudam.domain.intro.enums.IntroTargetLevel;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Size;

import java.util.List;
import java.util.Objects;

/**
 * 작성 중인 소개서 입력 (11.2.1). 모든 칸이 선택이고 글자 수 · 잘 맞는 학생과 강점의 개수 상한만 본다.
 * 필수 여부와 [기타] 내용은 정식 저장({@link IntroInputRequest})이 확인한다.
 */
public record IntroDraftRequest(

        @Size(max = 24, message = "학교 · 전공은 24자까지 쓸 수 있어요.")
        String schoolMajor,

        @Valid
        Choice<IntroCurrentStatus> currentStatus,

        @JsonAlias("targetLevel")
        @JsonFormat(with = JsonFormat.Feature.ACCEPT_SINGLE_VALUE_AS_ARRAY)
        List<@Valid Choice<IntroTargetLevel>> targetLevels,

        @Size(max = 3, message = "잘 맞는 학생은 3개까지 골라 주세요.")
        @JsonAlias("fitStudent")
        @JsonFormat(with = JsonFormat.Feature.ACCEPT_SINGLE_VALUE_AS_ARRAY)
        List<@Valid Choice<IntroFitStudent>> fitStudents,

        @Valid
        Choice<IntroExperience> experience,

        @Size(max = 2, message = "내 강점은 2개까지 골라 주세요.")
        List<@Valid Choice<IntroStrength>> strengths,

        @Valid
        Choice<IntroStyle> style,

        @Size(max = 80, message = "성과 · 내 경험 한 줄은 80자까지 쓸 수 있어요.")
        String achievementLine
) {

    /**
     * 칩 하나의 선택. 정식 저장과 달리 [기타] 내용이 비어 있어도 된다.
     */
    public record Choice<E extends Enum<E>>(

            E code,

            @Size(max = 20, message = "직접 입력은 20자까지 쓸 수 있어요.")
            String other
    ) {
    }

    /***
     * 함수 기능: 저장할 값으로 바꾼다. 쓰던 그대로 이어 쓰도록 공백은 다듬지 않는다.
     */
    public IntroDraftInputs toInputs() {
        return new IntroDraftInputs(
                schoolMajor,
                toChoice(currentStatus),
                toChoices(targetLevels),
                toChoices(fitStudents),
                toChoice(experience),
                toChoices(strengths),
                toChoice(style),
                achievementLine);
    }

    private static <E extends Enum<E>> List<IntroChoice<E>> toChoices(List<Choice<E>> choices) {
        return choices == null ? List.of()
                : choices.stream().map(IntroDraftRequest::toChoice).filter(Objects::nonNull).toList();
    }

    // 코드가 없으면 고르지 않은 칸이다. 기타가 아니면 other는 버린다 (정식 저장과 같음).
    private static <E extends Enum<E>> IntroChoice<E> toChoice(Choice<E> choice) {
        if (choice == null || choice.code() == null) {
            return null;
        }
        return new IntroChoice<>(choice.code(), "OTHER".equals(choice.code().name()) ? choice.other() : null);
    }
}
