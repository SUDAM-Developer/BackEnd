package com.sudam.domain.auth.service;

import com.sudam.domain.auth.enums.QaAccountPreset;
import com.sudam.domain.onboarding.service.OnboardingService;
import com.sudam.domain.user.dto.request.AgreeTermsRequest;
import com.sudam.domain.user.dto.request.SaveProfileRequest;
import com.sudam.domain.user.enums.Subject;
import com.sudam.domain.user.enums.TermsCode;
import com.sudam.domain.user.enums.UserStatus;
import com.sudam.domain.user.service.UserService;
import com.sudam.global.seed.DemoSeedService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

import java.util.List;

// QA 계정을 이름에 맞는 시작 상태로 채운다. 실제 온보딩 API와 같은 서비스를 불러 실제 가입과 같은 데이터가 된다.
@Slf4j
@Service
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "sudam.qa-login", name = "enabled", havingValue = "true")
public class QaAccountPreparer {

    private static final String QA_TEACHER_NAME = "QA선생님";

    private final UserService userService;
    private final OnboardingService onboardingService;
    private final DemoSeedService demoSeedService;

    // 로그인할 때마다 부르고, 모자란 단계만 채운다. 이미 지난 단계는 건드리지 않아 QA 중 바꾼 값이 유지된다.
    public void prepare(Long userId, String account) {
        QaAccountPreset.from(account).ifPresent(preset -> apply(userId, account, preset));
    }

    private void apply(Long userId, String account, QaAccountPreset preset) {
        // 시드는 약관 · 프로필 · 가입 단계까지 함께 만들고, 과외가 이미 있으면 아무것도 하지 않는다.
        if (preset.isSeed()) {
            demoSeedService.seed(account, false);
            return;
        }

        UserStatus status = userService.getMe(userId).status();
        if (status == UserStatus.TERMS_REQUIRED) {
            userService.agreeTerms(userId, new AgreeTermsRequest(List.of(TermsCode.values())));
            status = userService.getMe(userId).status();
        }
        if (preset.hasProfile() && status == UserStatus.PROFILE_REQUIRED) {
            userService.createProfile(userId, new SaveProfileRequest(QA_TEACHER_NAME, List.of(Subject.ENGLISH), null));
            status = UserStatus.STAGE_REQUIRED;
        }
        if (preset.getStage() != null && status == UserStatus.STAGE_REQUIRED) {
            onboardingService.chooseStage(userId, preset.getStage());
        }
        log.info("[QA 계정 준비] account={}, preset={}", account, preset);
    }
}
