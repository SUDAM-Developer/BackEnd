package com.sudam.domain.report.enums;

// AI 코멘트 초안 생성 상태
public enum AiStatus {
    PENDING, // 생성중
    DONE, // 생성 완료
    FAILED, // 생성 실패
    SKIPPED // 관찰 메모 0건 + 진도 기록 없음 -> AI를 부르지 않는다.
}
