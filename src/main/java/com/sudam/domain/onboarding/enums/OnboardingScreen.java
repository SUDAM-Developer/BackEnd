package com.sudam.domain.onboarding.enums;

/**
 * 준비 카드 단계를 눌렀을 때 갈 화면 (11.1.1).
 * INTRO_INPUT 11.2.1 · INTRO_PREVIEW 11.2.3 · INTRO_FULL 11.2.4 · STUDENT_INFO 11.3.1 · CURRICULUM 11.4.1 ·
 * TUTORING_FROM_CURRICULUM 11.4.3 · STUDENT_TAB 학생 탭. CURRICULUM은 #149, TUTORING_FROM_CURRICULUM(과외 만들기 다시 시작)은 #151부터 쓴다.
 */
public enum OnboardingScreen {
    INTRO_INPUT,
    INTRO_PREVIEW,
    INTRO_FULL,
    STUDENT_INFO,
    CURRICULUM,
    TUTORING_FROM_CURRICULUM,
    STUDENT_TAB,
}
