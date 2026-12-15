package com.sudam.domain.curriculum.dto.request;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

/**
 * 커리큘럼 고치기 (11.4.2). 보낸 것만 바꾼다.
 *
 * @param mainTextbookId 고를 주교재 후보 (선택)
 * @param stages         고친 단계 내용 (선택). 내용이 비면 이전 내용을 그대로 둔다
 */
public record CurriculumEditRequest(
        Long mainTextbookId,

        @Valid
        @Size(max = 4, message = "단계는 4개까지 고칠 수 있어요.")
        List<@NotNull(message = "단계 값이 올바르지 않습니다.") @Valid StageEdit> stages
) {

    public record StageEdit(
            @NotNull(message = "단계 순서를 보내 주세요.")
            Integer sortOrder,

            @Size(max = 200, message = "단계 내용은 200자 이내로 입력해 주세요.")
            String content
    ) {
    }
}
