package com.sudam.domain.user.enums;

// 온보딩 진행 상태.
public enum UserStatus {
    TERMS_REQUIRED, // 약관 동의 필요
    PROFILE_REQUIRED, // 프로필 등록 필요
    STAGE_REQUIRED, // 가입 마지막 단계(첫 과외 준비 / 이미 과외 중) 선택 필요 (1.1.5)
    ACTIVE, // 온보딩 완료
}
