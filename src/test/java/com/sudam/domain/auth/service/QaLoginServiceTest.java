package com.sudam.domain.auth.service;

import com.sudam.domain.auth.dto.TokenPair;
import com.sudam.domain.auth.exception.AuthException;
import com.sudam.domain.user.entity.User;
import com.sudam.domain.user.enums.Provider;
import com.sudam.domain.user.enums.Role;
import com.sudam.domain.user.service.UserService;
import com.sudam.global.security.token.TokenStore;
import com.sudam.global.security.util.JwtUtil;
import io.jsonwebtoken.Claims;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
@DisplayName("QaLoginService QA 테스트 로그인")
class QaLoginServiceTest {

    private static final String SECRET = "sudam-test-secret-key-for-jwt-unit-test-0123456789";
    private static final String KEY = "qa-login-key-0123456789";
    private static final Long USER_ID = 7L;

    @Mock
    private UserService userService;

    @Mock
    private TokenStore tokenStore;

    @Mock
    private QaAccountPreparer qaAccountPreparer;

    // 발급한 토큰의 클레임까지 확인하려고 JwtUtil은 실제 객체를 쓴다.
    private JwtUtil jwtUtil;
    private QaLoginService qaLoginService;

    @BeforeEach
    void setUp() {
        jwtUtil = new JwtUtil(SECRET, 1_800_000L, 1_209_600_000L);
        qaLoginService = new QaLoginService(userService, qaAccountPreparer, jwtUtil, tokenStore, KEY);
    }

    @Test
    @DisplayName("키와 QA 계정이 맞으면 qa- 계정으로 가입 · 조회하고 시작 상태를 채운 뒤 저장한 RT와 AT를 돌려준다")
    void 로그인_성공() {
        // given
        User user = mock(User.class);
        given(user.getId()).willReturn(USER_ID);
        given(user.getRole()).willReturn(Role.TEACHER);
        given(userService.findOrCreate(Provider.KAKAO, "qa-1", "qa-1@sudam.test")).willReturn(user);

        // when
        TokenPair tokens = qaLoginService.login("qa-1", KEY);

        // then
        Claims access = jwtUtil.parseAccessToken(tokens.accessToken());
        assertThat(access.getSubject()).isEqualTo(String.valueOf(USER_ID));
        assertThat(jwtUtil.getRole(access)).isEqualTo(Role.TEACHER);
        verify(qaAccountPreparer).prepare(USER_ID, "qa-1");
        verify(tokenStore).saveRefreshToken(USER_ID, tokens.refreshToken());
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"wrong-key-0123456789", "qa-login-key-012345678"})
    @DisplayName("키가 없거나 다르면 AUTH401_7 예외가 발생하고 회원을 건드리지 않는다")
    void 키가_다르면_예외(String key) {
        // when & then
        assertThatThrownBy(() -> qaLoginService.login("qa-1", key))
                .isInstanceOf(AuthException.class)
                .extracting(e -> ((AuthException) e).getErrorCode().getCode())
                .isEqualTo("AUTH401_7");

        verify(userService, never()).findOrCreate(any(), anyString(), anyString());
        verify(tokenStore, never()).saveRefreshToken(anyLong(), anyString());
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"4512345678", "qa-", "QA-1", "qa_1", "seed-teacher-1", "qa-1 ", "qa-12345678901234567890123456789012345678901"})
    @DisplayName("qa- 형식이 아닌 계정(실제 카카오 회원번호 포함)이면 AUTH400_2 예외가 발생한다")
    void QA_계정이_아니면_예외(String account) {
        // when & then
        assertThatThrownBy(() -> qaLoginService.login(account, KEY))
                .isInstanceOf(AuthException.class)
                .extracting(e -> ((AuthException) e).getErrorCode().getCode())
                .isEqualTo("AUTH400_2");

        verify(userService, never()).findOrCreate(any(), anyString(), anyString());
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"   ", "short-key"})
    @DisplayName("켜져 있는데 키가 비었거나 16자보다 짧으면 빈 생성(기동)이 실패한다")
    void 키가_짧으면_기동_실패(String key) {
        // when & then
        assertThatThrownBy(() -> new QaLoginService(userService, qaAccountPreparer, jwtUtil, tokenStore, key))
                .isInstanceOf(IllegalStateException.class);
    }
}
