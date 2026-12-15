package com.sudam.global.config;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.DefaultCorsProcessor;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 브라우저가 보내는 CORS 사전 요청을 실제 설정 빈과 스프링 CORS 처리기로 검사한다.
 * 컨트롤러 슬라이스 테스트는 Origin을 보내지 않아 CORS를 거치지 않으므로 따로 둔다.
 */
class SecurityConfigCorsTest {

    private static final String FRONT_ORIGIN = "http://localhost:8081";

    // corsConfigurationSource는 생성자 의존성을 쓰지 않는다.
    private final CorsConfigurationSource source = new SecurityConfig(null, null, null, null, null, null, null)
            .corsConfigurationSource(List.of(FRONT_ORIGIN));

    @Test
    @DisplayName("허용 출처가 멱등 키를 실어 사전 요청하면 통과하고 허용 헤더에 멱등 키가 들어 있다")
    void preflightWithIdempotencyKeyPasses() throws Exception {
        MockHttpServletRequest request = preflight(FRONT_ORIGIN, "authorization, content-type, idempotency-key");
        MockHttpServletResponse response = new MockHttpServletResponse();

        boolean accepted = process(request, response);

        assertThat(accepted).isTrue();
        assertThat(response.getStatus()).isEqualTo(200);
        assertThat(response.getHeader(HttpHeaders.ACCESS_CONTROL_ALLOW_HEADERS))
                .containsIgnoringCase("idempotency-key");
    }

    @Test
    @DisplayName("허용 출처의 실제 응답은 Idempotent-Replayed 헤더를 노출한다")
    void actualResponseExposesReplayedHeader() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/v1/tutorings");
        request.addHeader(HttpHeaders.ORIGIN, FRONT_ORIGIN);
        MockHttpServletResponse response = new MockHttpServletResponse();

        boolean accepted = process(request, response);

        assertThat(accepted).isTrue();
        assertThat(response.getHeader(HttpHeaders.ACCESS_CONTROL_EXPOSE_HEADERS))
                .isEqualTo("Idempotent-Replayed");
    }

    @Test
    @DisplayName("허용하지 않은 출처의 사전 요청은 403이다")
    void preflightFromUnknownOriginIsRejected() throws Exception {
        MockHttpServletRequest request = preflight("https://evil.example", "idempotency-key");
        MockHttpServletResponse response = new MockHttpServletResponse();

        boolean accepted = process(request, response);

        assertThat(accepted).isFalse();
        assertThat(response.getStatus()).isEqualTo(403);
    }

    @Test
    @DisplayName("목록에 없는 헤더를 실은 사전 요청은 403이다")
    void preflightWithUnknownHeaderIsRejected() throws Exception {
        MockHttpServletRequest request = preflight(FRONT_ORIGIN, "x-unknown");
        MockHttpServletResponse response = new MockHttpServletResponse();

        boolean accepted = process(request, response);

        assertThat(accepted).isFalse();
        assertThat(response.getStatus()).isEqualTo(403);
    }

    private MockHttpServletRequest preflight(String origin, String requestHeaders) {
        MockHttpServletRequest request = new MockHttpServletRequest("OPTIONS", "/api/v1/tutorings");
        request.addHeader(HttpHeaders.ORIGIN, origin);
        request.addHeader(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "POST");
        request.addHeader(HttpHeaders.ACCESS_CONTROL_REQUEST_HEADERS, requestHeaders);
        return request;
    }

    private boolean process(MockHttpServletRequest request, MockHttpServletResponse response) throws Exception {
        CorsConfiguration configuration = source.getCorsConfiguration(request);
        return new DefaultCorsProcessor().processRequest(configuration, request, response);
    }
}
