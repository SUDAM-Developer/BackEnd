package com.sudam.domain.share.repository;

import lombok.Builder;

import java.time.LocalDateTime;

@Builder
public record MakeupShareSentAt(
        Long makeupRequestId, // 보강 요청 ID (link_shares.source_id)
        LocalDateTime sentAt  // 그 요청으로 마지막에 보낸 보강 카톡 시각
) {
}
