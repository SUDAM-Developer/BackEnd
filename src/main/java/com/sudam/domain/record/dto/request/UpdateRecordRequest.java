package com.sudam.domain.record.dto.request;

import com.sudam.domain.record.dto.request.SaveRecordRequest.ProgressRequest;
import com.sudam.domain.record.enums.HomeworkResult;
import com.sudam.domain.record.enums.Understanding;
import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;
import java.util.Objects;

// 회차 기록 수정 요청
public record UpdateRecordRequest(

        @Size(max = 5, message = "교재는 5개까지 기록할 수 있습니다.")
        List<@Valid ProgressRequest> progress, // 교재별 진도. [안 함] 교재는 빼고 보낸다. 비거나 없으면 진도 없이 저장

        @NotNull(message = "이해도를 선택해 주세요.")
        Understanding understanding,

        HomeworkResult previousHomeworkResult,

        @Size(max = 100, message = "다음 숙제는 100자 이내로 입력해 주세요.")
        String nextHomework,

        @Size(max = 100, message = "관찰 메모는 100자 이내로 입력해 주세요.")
        String observationMemo
) {

    // progress를 빼고 보내도(null) 서비스가 빈 목록으로 다루도록 맞춘다.
    public UpdateRecordRequest {
        progress = progress == null ? List.of() : progress;
    }

    // 같은 교재가 두 줄이면 session_progress 유니크 제약에서 500이 나기 전에 400으로 막는다.
    @AssertTrue(message = "같은 교재를 두 번 입력할 수 없습니다.")
    public boolean isTextbookIdsUnique() {
        if (progress == null) {
            return true;
        }
        return progress.stream()
                .filter(Objects::nonNull)
                .map(ProgressRequest::textbookId)
                .distinct()
                .count() == progress.size();
    }
}
