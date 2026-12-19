package com.sudam.domain.auth.service;

import com.sudam.domain.onboarding.service.OnboardingService;
import com.sudam.domain.user.dto.request.AgreeTermsRequest;
import com.sudam.domain.user.dto.request.SaveProfileRequest;
import com.sudam.domain.user.dto.response.MeResponse;
import com.sudam.domain.user.enums.OnboardingStage;
import com.sudam.domain.user.enums.Role;
import com.sudam.domain.user.enums.Subject;
import com.sudam.domain.user.enums.TermsCode;
import com.sudam.domain.user.enums.UserStatus;
import com.sudam.domain.user.service.UserService;
import com.sudam.global.seed.DemoSeedService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

@ExtendWith(MockitoExtension.class)
@DisplayName("QaAccountPreparer QA 계정 시작 상태")
class QaAccountPreparerTest {

    private static final Long USER_ID = 7L;

    @Mock
    private UserService userService;

    @Mock
    private OnboardingService onboardingService;

    @Mock
    private DemoSeedService demoSeedService;

    @InjectMocks
    private QaAccountPreparer qaAccountPreparer;

    @ParameterizedTest
    @ValueSource(strings = {"qa-1", "qa-new", "qa-termsx", "qa-front-seed"})
    @DisplayName("시작 상태 이름이 아닌 계정은 아무것도 채우지 않는다 (약관 동의 전)")
    void 시작_상태가_없는_계정은_그대로(String account) {
        // when
        qaAccountPreparer.prepare(USER_ID, account);

        // then
        verifyNoInteractions(userService, onboardingService, demoSeedService);
    }

    @Test
    @DisplayName("qa-terms는 약관 동의만 하고 프로필은 만들지 않는다")
    void 약관까지만() {
        // given
        given(userService.getMe(USER_ID)).willReturn(me(UserStatus.TERMS_REQUIRED), me(UserStatus.PROFILE_REQUIRED));

        // when
        qaAccountPreparer.prepare(USER_ID, "qa-terms");

        // then
        verify(userService).agreeTerms(USER_ID, new AgreeTermsRequest(List.of(TermsCode.values())));
        verify(userService, never()).createProfile(anyLong(), any());
        verifyNoInteractions(onboardingService);
    }

    @Test
    @DisplayName("새 qa-preparing-2는 약관 동의 · 프로필 · 첫 과외 준비 단계 선택까지 채운다")
    void 처음부터_준비_중까지() {
        // given
        given(userService.getMe(USER_ID)).willReturn(me(UserStatus.TERMS_REQUIRED), me(UserStatus.PROFILE_REQUIRED));

        // when
        qaAccountPreparer.prepare(USER_ID, "qa-preparing-2");

        // then
        verify(userService).agreeTerms(USER_ID, new AgreeTermsRequest(List.of(TermsCode.values())));
        verify(userService).createProfile(USER_ID, new SaveProfileRequest("QA선생님", List.of(Subject.ENGLISH), null));
        verify(onboardingService).chooseStage(USER_ID, OnboardingStage.PREPARING);
    }

    @Test
    @DisplayName("가입 단계만 남은 qa-teaching은 단계 선택만 한다")
    void 모자란_단계만_채움() {
        // given
        given(userService.getMe(USER_ID)).willReturn(me(UserStatus.STAGE_REQUIRED));

        // when
        qaAccountPreparer.prepare(USER_ID, "qa-teaching");

        // then
        verify(userService, never()).agreeTerms(anyLong(), any());
        verify(userService, never()).createProfile(anyLong(), any());
        verify(onboardingService).chooseStage(USER_ID, OnboardingStage.TEACHING);
    }

    @Test
    @DisplayName("온보딩을 마친 계정은 QA 중 바꾼 값을 덮어쓰지 않도록 아무것도 하지 않는다")
    void 온보딩_완료면_그대로() {
        // given
        given(userService.getMe(USER_ID)).willReturn(me(UserStatus.ACTIVE));

        // when
        qaAccountPreparer.prepare(USER_ID, "qa-preparing");

        // then
        verify(userService, never()).agreeTerms(anyLong(), any());
        verify(userService, never()).createProfile(anyLong(), any());
        verifyNoInteractions(onboardingService);
    }

    @Test
    @DisplayName("qa-seed-1은 그 계정 이름으로 시연용 가상 데이터를 만든다 (리셋 없이)")
    void 시드_계정은_가상_데이터() {
        // when
        qaAccountPreparer.prepare(USER_ID, "qa-seed-1");

        // then
        verify(demoSeedService).seed("qa-seed-1", false);
        verifyNoInteractions(userService, onboardingService);
    }

    @Test
    @DisplayName("시드 계정이 아니면 가상 데이터를 만들지 않는다")
    void 시드_계정이_아니면_가상_데이터_없음() {
        // given
        given(userService.getMe(USER_ID)).willReturn(me(UserStatus.ACTIVE));

        // when
        qaAccountPreparer.prepare(USER_ID, "qa-teaching");

        // then
        verify(demoSeedService, never()).seed(anyString(), anyBoolean());
    }

    private MeResponse me(UserStatus status) {
        return new MeResponse(Role.TEACHER, null, status);
    }
}
