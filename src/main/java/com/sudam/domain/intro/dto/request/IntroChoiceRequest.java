package com.sudam.domain.intro.dto.request;

import com.sudam.domain.intro.dto.IntroChoice;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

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
     * 함수 기능: 저장할 값으로 바꾼다. 기타가 아니면 other를 버리고, 기타면 앞뒤 공백을 지운다.
     */
    public IntroChoice<E> toChoice() {
        return new IntroChoice<>(code, isOther() ? other.strip() : null);
    }
}
