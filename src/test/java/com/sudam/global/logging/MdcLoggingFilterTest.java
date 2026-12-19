package com.sudam.global.logging;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.util.HashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("MdcLoggingFilter 요청 MDC")
class MdcLoggingFilterTest {

    private final MdcLoggingFilter filter = new MdcLoggingFilter();

    @AfterEach
    void tearDown() {
        MDC.clear();
    }

    @Test
    @DisplayName("요청 처리 중에는 MDC에 8자 traceId · method · 쿼리스트링을 뺀 uri가 들어 있다")
    void 처리_중_MDC_값() throws Exception {
        // given
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v1/qa-auth/login");
        request.setQueryString("account=qa-1&key=secret");
        Map<String, String> captured = new HashMap<>();
        FilterChain chain = (req, res) -> captured.putAll(MDC.getCopyOfContextMap());

        // when
        filter.doFilter(request, new MockHttpServletResponse(), chain);

        // then
        assertThat(captured.get(MdcLoggingFilter.TRACE_ID)).hasSize(8);
        assertThat(captured.get(MdcLoggingFilter.HTTP_METHOD)).isEqualTo("GET");
        assertThat(captured.get(MdcLoggingFilter.URI)).isEqualTo("/api/v1/qa-auth/login");
    }

    @Test
    @DisplayName("응답 헤더 X-Trace-Id는 처리 중 MDC의 traceId와 같고, 끝나면 MDC가 비워진다")
    void 헤더와_traceId_일치() throws Exception {
        // given
        MockHttpServletResponse response = new MockHttpServletResponse();
        Map<String, String> captured = new HashMap<>();
        FilterChain chain = (req, res) -> captured.putAll(MDC.getCopyOfContextMap());

        // when
        filter.doFilter(new MockHttpServletRequest("POST", "/api/v1/tutorings"), response, chain);

        // then
        assertThat(response.getHeader(MdcLoggingFilter.TRACE_ID_HEADER)).isEqualTo(captured.get(MdcLoggingFilter.TRACE_ID));
        assertThat(MDC.getCopyOfContextMap()).isNullOrEmpty();
    }

    @Test
    @DisplayName("처리 중 예외가 나도 끝나면 MDC가 비워진다")
    void 예외가_나도_MDC_비움() {
        // given
        FilterChain chain = (req, res) -> {
            throw new ServletException("처리 실패");
        };

        // when & then
        assertThatThrownBy(() -> filter.doFilter(
                new MockHttpServletRequest("GET", "/api/v1/home/todos"), new MockHttpServletResponse(), chain))
                .isInstanceOf(ServletException.class);
        assertThat(MDC.getCopyOfContextMap()).isNullOrEmpty();
    }
}
