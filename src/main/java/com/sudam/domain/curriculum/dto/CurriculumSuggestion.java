package com.sudam.domain.curriculum.dto;

import com.sudam.domain.tutoring.enums.PaymentTiming;

import java.util.List;

/**
 * 수업 일정 제안 (curricula.suggestion JSON). 과외 만들기(11.4.3)가 미리 채우는 값이다.
 *
 * @param days              요일 (예: 수, 토)
 * @param startTime         시작 '18:00'
 * @param endTime           끝 '19:30'
 * @param settlementLessons 정산 회차 = min(8, 주 n회 × 4)
 * @param paymentTiming     선불
 * @param feeExample        수업료 예시 = 정산 회차 × 회당 단가(설정값)
 */
public record CurriculumSuggestion(
        List<String> days,
        String startTime,
        String endTime,
        int settlementLessons,
        PaymentTiming paymentTiming,
        int feeExample
) {

    public CurriculumSuggestion {
        days = List.copyOf(days);
    }
}
