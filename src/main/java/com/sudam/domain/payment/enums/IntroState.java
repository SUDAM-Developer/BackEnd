package com.sudam.domain.payment.enums;

/**
 * 설정 '결제 · 이용권'의 소개서 전문 상태 (계산값, 1.2.5).
 * UNLOCKED 묶음 승인됨 / PENDING 묶음 승인 대기 / NONE 그 외. 진단만 본 상태는 소개서 작업에서 더한다.
 */
public enum IntroState {
    NONE,
    PENDING,
    UNLOCKED,
}
