package com.sudam.domain.intro.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * 칸 [직접 수정] → [완료] (11.2.4).
 */
public record IntroSectionEditRequest(

        @NotBlank(message = "내용을 입력해 주세요.")
        @Size(max = 1000, message = "한 칸은 1,000자까지 쓸 수 있어요.")
        String body
) {
}
