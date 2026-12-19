package com.sudam.domain.session.repository;

import lombok.Builder;

import java.time.LocalDate;

// 사이클별 인정 회차 기간. 여러 사이클을 한 쿼리로 모아 조회할 때 쓰는 결과 타입
@Builder
public record CycleRecognizedPeriod(
        Long cycleId, // 사이클 ID
        LocalDate firstDate, // 그 사이클 인정 회차의 첫 수업일
        LocalDate lastDate // 그 사이클 인정 회차의 마지막 수업일
) {
}
