package com.sudam.domain.record.dto.response;

import com.sudam.domain.settlement.dto.SettlementResult;
import lombok.Builder;

// 수업 기록 저장 응답. 저장한 회차와, 그 회차가 속한 사이클의 진행 현황 · 정산 결과를 담는다.
@Builder
public record SaveRecordResponse(
        Long sessionId, // 이번 기록으로 만든 회차(sessions) ID
        int noInCycle, // 이 회차가 사이클 안에서 몇 번째 인정 회차인지 (1부터). 지난 수업을 늦게 기록하면 마지막 번호가 아닐 수 있다
        CycleSummary cycle, // 회차가 속한 진행 중 사이클의 현황
        Settlement settlement // 이번 기록으로 정산이 실행됐는지와 그 결과
) {
    @Builder
    public record CycleSummary(
            int cycleNo, // 사이클 번호 (과외 안에서 1부터)
            int recognizedCount, // 지금까지 이 사이클에 쌓인 인정 회차 수 (이번 기록 포함)
            int settlementSessionCount // 이 사이클의 정산 회차. 인정 회차 수가 이 값에 닿으면 정산 대상이다
    ) {
    }

    @Builder
    public record Settlement(
            boolean settled, // 이번 기록으로 정산을 실행했는지
            Long cycleId, // 정산된 사이클 ID. 정산하지 않았으면 null
            Long reportId, // 정산하며 만든 정산 리포트 ID. 정산하지 않았으면 null
            Long invoiceId // 정산하며 만든 교육비 청구 ID. 정산하지 않았으면 null
    ) {
    }

    // 기록 저장 응답을 만든다. cycleNo는 정산했다면 방금 닫은 사이클이고, 정산 결과는 정산 실행이 돌려준 값을 그대로 싣는다.
    public static SaveRecordResponse of(Long sessionId, int noInCycle, int cycleNo, int recognizedCount,
                                        int settlementSessionCount, SettlementResult settlement) {
        return SaveRecordResponse.builder()
                .sessionId(sessionId)
                .noInCycle(noInCycle)
                .cycle(CycleSummary.builder()
                        .cycleNo(cycleNo)
                        .recognizedCount(recognizedCount)
                        .settlementSessionCount(settlementSessionCount)
                        .build())
                .settlement(Settlement.builder()
                        .settled(settlement.settled())
                        .cycleId(settlement.cycleId())
                        .reportId(settlement.reportId())
                        .invoiceId(settlement.invoiceId())
                        .build())
                .build();
    }
}
