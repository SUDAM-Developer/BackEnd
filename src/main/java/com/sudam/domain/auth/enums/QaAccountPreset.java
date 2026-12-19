package com.sudam.domain.auth.enums;

import com.sudam.domain.user.enums.OnboardingStage;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

import java.util.Arrays;
import java.util.Optional;

// QA 계정 이름으로 정하는 시작 상태. 이름 그대로(qa-seed)이거나 뒤에 -를 붙인 이름(qa-seed-2)이면 적용한다.
@RequiredArgsConstructor
public enum QaAccountPreset {

    TERMS("qa-terms", false, null, false), // 약관 동의까지 → 프로필 입력 화면
    PROFILE("qa-profile", true, null, false), // 프로필까지 → 가입 단계 선택 화면
    PREPARING("qa-preparing", true, OnboardingStage.PREPARING, false), // 첫 과외 준비, 과외 없음 → 준비 중 홈 (탭 잠금)
    TEACHING("qa-teaching", true, OnboardingStage.TEACHING, false), // 이미 과외 중, 과외 없음 → 빈 홈
    SEED("qa-seed", true, OnboardingStage.TEACHING, true), // 시연용 가상 데이터 (과외 5개)
    ;

    private final String accountName; // 계정 이름 (users.provider_id)
    private final boolean hasProfile; // 프로필까지 만드는지
    @Getter
    private final OnboardingStage stage; // 고를 가입 단계. null이면 고르지 않는다
    @Getter
    private final boolean isSeed; // 시연용 가상 데이터를 붙이는지

    // Lombok은 boolean hasProfile의 게터를 isHasProfile로 만들어서 직접 둔다.
    public boolean hasProfile() {
        return hasProfile;
    }

    // 계정 이름에 맞는 시작 상태. 없으면 아무것도 채우지 않는 새 계정(약관 동의 전)이다.
    public static Optional<QaAccountPreset> from(String account) {
        return Arrays.stream(values())
                .filter(preset -> account.equals(preset.accountName) || account.startsWith(preset.accountName + "-"))
                .findFirst();
    }
}
