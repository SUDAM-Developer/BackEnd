package com.sudam.domain.share.dto.response;

import com.sudam.domain.share.entity.LinkShare;
import com.sudam.domain.share.enums.ShareStatus;

import java.time.LocalDateTime;

public record ShareSentResponse(

        Long shareId, // 공유 기록 ID

        ShareStatus status, // 공유 상태. 항상 SENT

        LocalDateTime sentAt // 보낸 것으로 확인한 시각. 이미 보낸 기록이면 처음 확인한 시각
) {

    public static ShareSentResponse from(LinkShare share) {
        return new ShareSentResponse(share.getId(), share.getStatus(), share.getSentAt());
    }
}
