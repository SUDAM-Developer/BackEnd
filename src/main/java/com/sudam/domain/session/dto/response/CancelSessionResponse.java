package com.sudam.domain.session.dto.response;

import com.sudam.domain.session.enums.CancelReason;
import com.sudam.domain.settlement.dto.SettlementResult;
import lombok.Builder;

 // 휴강 저장 응답.
@Builder
public record CancelSessionResponse(

        // 휴강한 회차 ID. [보강 조율하기] → 보강 요청의 sessionId
        Long sessionId,

        CancelReason cancelReason,

        // 회차로 인정되는지 ('회차로 인정되지 않아요')
        boolean isRecognized,

        // 진행 중 사이클의 인정 회차 / 정산 회차 ('인정 회차는 그대로 0/8'). 정산했으면 방금 닫은 사이클 기준
        int recognizedCount,
        int settlementSessionCount,

        // [보강 조율하기]를 보여 줄지. 미인정 휴강이고 카톡을 받을 수 있는 학부모가 있을 때 true (초대 수락 전 포함)
        boolean canRequestMakeup,

        // 인정 휴강으로 정산 회차에 닿았을 때만 settled = true
        SettlementResult settlement
) {
}
