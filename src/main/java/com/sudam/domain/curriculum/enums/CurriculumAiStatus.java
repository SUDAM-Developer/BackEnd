package com.sudam.domain.curriculum.enums;

/**
 * 커리큘럼 생성 상태: 생성 중 / 완료 / 실패(이용권 차감 없음 + [다시 시도]).
 */
public enum CurriculumAiStatus {
    PENDING,
    DONE,
    FAILED,
}
