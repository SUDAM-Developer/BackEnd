package com.sudam.global.security.filter;

import com.sudam.domain.user.enums.Role;
import com.sudam.global.logging.MdcLoggingFilter;
import com.sudam.global.security.token.TokenStore;
import com.sudam.global.security.util.JwtUtil;
import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.slf4j.MDC;
import org.springframework.http.HttpHeaders;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.BDDMockito.given;

@ExtendWith(MockitoExtension.class)
@DisplayName("JwtAuthenticationFilter 요청 MDC의 userId")
class JwtAuthenticationFilterTest {

    private static final String SECRET = "sudam-test-secret-key-for-jwt-unit-test-0123456789";
    private static final Long USER_ID = 7L;

    @Mock
    private TokenStore tokenStore;

    // 실제 토큰으로 검증 흐름을 타야 해서 JwtUtil은 목으로 대체하지 않는다.
    private JwtUtil jwtUtil;
    private JwtAuthenticationFilter filter;

    @BeforeEach
    void setUp() {
        jwtUtil = new JwtUtil(SECRET, 1_800_000L, 1_209_600_000L);
        filter = new JwtAuthenticationFilter(jwtUtil, tokenStore);
    }

    @AfterEach
    void tearDown() {
        MDC.clear();
        SecurityContextHolder.clearContext();
    }

    @Test
    @DisplayName("유효한 액세스 토큰이면 체인 안에서 MDC에 userId가 있다")
    void 유효한_토큰이면_userId() throws Exception {
        // given
        given(tokenStore.isBlacklisted(anyString())).willReturn(false);
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v1/home/todos");
        request.addHeader(HttpHeaders.AUTHORIZATION,
                JwtUtil.BEARER_PREFIX + jwtUtil.createAccessToken(USER_ID, Role.TEACHER));
        AtomicReference<String> captured = new AtomicReference<>();
        FilterChain chain = (req, res) -> captured.set(MDC.get(MdcLoggingFilter.USER_ID));

        // when
        filter.doFilter(request, new MockHttpServletResponse(), chain);

        // then
        assertThat(captured.get()).isEqualTo(String.valueOf(USER_ID));
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"Bearer invalid-token", "KakaoAK admin-key"})
    @DisplayName("토큰이 없거나 잘못됐거나 Bearer가 아니면 MDC에 userId가 없다")
    void 토큰이_없거나_잘못되면_userId_없음(String authorization) throws Exception {
        // given
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v1/links/token");
        if (authorization != null) {
            request.addHeader(HttpHeaders.AUTHORIZATION, authorization);
        }
        AtomicReference<String> captured = new AtomicReference<>("not-called");
        FilterChain chain = (req, res) -> captured.set(MDC.get(MdcLoggingFilter.USER_ID));

        // when
        filter.doFilter(request, new MockHttpServletResponse(), chain);

        // then
        assertThat(captured.get()).isNull();
    }
}
