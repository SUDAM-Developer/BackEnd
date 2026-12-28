package com.sudam.domain.intro.dto.request;

import com.sudam.domain.intro.dto.IntroChoice;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;
import java.util.Objects;

/**
 * 칩 하나의 선택 (11.2.1). [기타]를 고르면 아래 입력칸(1~20자)을 채워야 고른 것으로 본다.
 */
public record IntroChoiceRequest<E extends Enum<E>>(

        @NotNull(message = "항목을 골라 주세요.")
        E code,

        @Size(max = 20, message = "직접 입력은 20자까지 쓸 수 있어요.")
        String other
) {

    @AssertTrue(message = "기타를 고르면 내용을 입력해 주세요.")
    public boolean isOtherFilled() {
        return !isOther() || (other != null && !other.isBlank());
    }

    public boolean isOther() {
        return code != null && "OTHER".equals(code.name());
    }

    /***
     * 함수 기능: 여러 개 고르는 칸에서 같은 칩을 두 번 골랐는지 본다 (기타도 하나로 센다). 빈 값은 다른 검사가 막는다.
     * @return 겹치는 칩이 없으면 true
     */
    public static boolean isDistinct(List<? extends IntroChoiceRequest<?>> choices) {
        if (choices == null) {
            return true;
        }
        List<Enum<?>> codes = choices.stream().filter(Objects::nonNull).<Enum<?>>map(IntroChoiceRequest::code).toList();
        return codes.stream().distinct().count() == codes.size();
    }

    /***
     * 함수 기능: 저장할 값으로 바꾼다. 기타가 아니면 other를 버리고, 기타면 앞뒤 공백을 지운다.
     */
    public IntroChoice<E> toChoice() {
        return new IntroChoice<>(code, isOther() ? other.strip() : null);
    }
}
