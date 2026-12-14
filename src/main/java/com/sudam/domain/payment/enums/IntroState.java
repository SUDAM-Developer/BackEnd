package com.sudam.domain.payment.enums;

/**
 * 소개서 전문 상태 (계산값, 1.2.5 · 11.2). 설정 '결제 · 이용권'과 소개서 화면 분기에 같이 쓴다.
 * UNLOCKED 묶음 승인됨 / PENDING 묶음 승인 대기 / DIAGNOSED 무료 진단만 봄 / NONE 그 외.
 */
public enum IntroState {
    NONE,
    DIAGNOSED,
    PENDING,
    UNLOCKED,
    ;

    /***
     * 함수 기능: 우선순위 UNLOCKED > PENDING > DIAGNOSED > NONE으로 상태를 고른다.
     * @param unlocked      teacher_profiles.intro_unlocked_at이 있음
     * @param bundlePending 묶음 결제 요청이 승인 대기
     * @param diagnosed     teacher_intros.diagnosed_at이 있음 (입력만 저장한 행은 진단 전)
     */
    public static IntroState of(boolean unlocked, boolean bundlePending, boolean diagnosed) {
        if (unlocked) {
            return UNLOCKED;
        }
        if (bundlePending) {
            return PENDING;
        }
        return diagnosed ? DIAGNOSED : NONE;
    }
}
