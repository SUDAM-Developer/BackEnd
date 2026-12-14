package com.sudam.domain.intro.enums;

/**
 * 소개서 생성 상태: 생성 중 / 완료 / 실패(입력값 유지 + [다시 시도]). AI 생성 작업이 채운다.
 */
public enum IntroAiStatus {
    PENDING,
    DONE,
    FAILED,
}
