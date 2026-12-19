package com.sudam.domain.tutoring.dto.response;

import lombok.Builder;

import java.time.LocalDateTime;

// 학부모 링크 자녀 알림 동의 결과 (#125).
@Builder
public record GuardianConsentResponse(
        boolean agreed, // 항상 true
        LocalDateTime agreedAt // 처음 동의한 시각 (다시 불러도 바뀌지 않는다)
) {
}
