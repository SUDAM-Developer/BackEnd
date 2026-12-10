package com.sudam.domain.makeup.dto.response;

public record CreateMakeupResponse(

        // 보강 요청 ID. 카톡 공유(POST /shares, kind = MAKEUP)의 sourceId
        Long makeupRequestId,

        // 휴강한 회차 ID. 일정 화면의 그 회차 갱신용
        Long canceledSessionId
) {
}
