package com.sudam.global.logging;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.UUID;

// 요청마다 traceId · method · uri를 MDC에 넣어 그 요청의 모든 로그에 붙이고, 끝나면 status · latency를 담아 한 줄 남긴 뒤 비운다.
// 보안 필터에서 거절된 요청(401 · CORS)까지 남기고 latency가 요청 전체 시간이 되도록 모든 필터보다 앞에 둔다.
@Slf4j
@Order(Ordered.HIGHEST_PRECEDENCE)
@Component
public class MdcLoggingFilter extends OncePerRequestFilter {

    public static final String TRACE_ID_HEADER = "X-Trace-Id";
    public static final String TRACE_ID = "traceId";
    public static final String HTTP_METHOD = "httpMethod";
    public static final String URI = "uri";
    public static final String USER_ID = "userId"; // 인증된 요청만. JwtAuthenticationFilter가 넣는다
    public static final String STATUS = "status";
    public static final String LATENCY = "latency";

    private static final int TRACE_ID_LENGTH = 8;

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {

        long start = System.currentTimeMillis();
        String traceId = UUID.randomUUID().toString().substring(0, TRACE_ID_LENGTH);
        MDC.put(TRACE_ID, traceId);
        MDC.put(HTTP_METHOD, request.getMethod());
        // 쿼리스트링은 QA 로그인 키 같은 값이 남지 않게 뺀다.
        MDC.put(URI, request.getRequestURI());
        // 응답 본문이 쓰이면 헤더를 더 붙일 수 없어서 체인보다 먼저 넣는다.
        response.setHeader(TRACE_ID_HEADER, traceId);

        try {
            chain.doFilter(request, response);
        } finally {
            // status · latency는 끝나야 알 수 있어서, 이 한 줄이 그 값을 남기는 유일한 로그다.
            MDC.put(STATUS, String.valueOf(response.getStatus()));
            MDC.put(LATENCY, String.valueOf(System.currentTimeMillis() - start));
            log.info("[요청 완료] {} {} status={} latency={}ms",
                    MDC.get(HTTP_METHOD), MDC.get(URI), MDC.get(STATUS), MDC.get(LATENCY));
            // 톰캣이 스레드를 재사용하므로 비우지 않으면 다음 요청 로그에 값이 섞인다.
            MDC.clear();
        }
    }
}
