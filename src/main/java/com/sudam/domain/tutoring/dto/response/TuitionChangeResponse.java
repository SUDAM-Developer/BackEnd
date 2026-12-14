package com.sudam.domain.tutoring.dto.response;

import java.time.LocalDate;

/**
 * 수업료 변경 결과 (2.5.1). 학생 상세 policyHistory의 예정 줄과 같은 값이다.
 *
 * @param policyId           새로 만든(또는 덮어쓴) 예정 정책
 * @param effectiveCycleNo   적용 시작 사이클 (진행 중 + 1)
 * @param effectiveFromDate  다음 사이클 첫 수업 예상일 ('O월 O일 사이클부터'). 예측할 수 없으면 null
 * @param previousTuitionFee 지금 사이클 수업료
 * @param unitPrice          새 회당 단가 (수업료 ÷ 정산 회차, 원 미만 버림)
 * @param overwritten        이미 있던 예정 이력을 덮어썼으면 true
 */
public record TuitionChangeResponse(
        Long policyId,
        int effectiveCycleNo,
        LocalDate effectiveFromDate,
        int tuitionFee,
        int previousTuitionFee,
        int unitPrice,
        boolean overwritten
) {
}
