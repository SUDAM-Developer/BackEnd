package com.sudam.domain.payment.controller;

import com.sudam.domain.payment.dto.response.AdminPaymentRequestResponse;
import com.sudam.domain.payment.enums.PaymentProduct;
import com.sudam.domain.payment.enums.PaymentRequestStatus;
import com.sudam.domain.payment.exception.PaymentException;
import com.sudam.domain.payment.exception.code.PaymentErrorCode;
import com.sudam.domain.payment.service.AdminPaymentService;
import com.sudam.domain.user.enums.Role;
import com.sudam.global.security.oauth2.CustomOAuth2User;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import java.time.LocalDateTime;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.never;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(AdminPaymentController.class)
@Import(AdminPaymentControllerTest.TestSecurityConfig.class)
@DisplayName("AdminPaymentController 요청 바인딩 · 응답 형식")
class AdminPaymentControllerTest {

    private static final Long ADMIN_ID = 99L;
    private static final String URL = "/api/v1/admin/payment-requests";

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean private AdminPaymentService adminPaymentService;

    private static AdminPaymentRequestResponse processed(PaymentRequestStatus status, String reason) {
        return new AdminPaymentRequestResponse(10L, 1L, "한서윤", "teacher@sudam.app", "한서윤",
                PaymentProduct.BUNDLE, "소개서 전문 + 커리큘럼", 12900, status,
                LocalDateTime.of(2026, 12, 14, 14, 10), LocalDateTime.of(2026, 12, 14, 15, 2), reason);
    }

    @Test
    @DisplayName("승인은 200 · PAYMENT200_6이다")
    void 승인() throws Exception {
        // given
        given(adminPaymentService.approve(ADMIN_ID, 10L)).willReturn(processed(PaymentRequestStatus.APPROVED, null));

        // when & then
        mockMvc.perform(post(URL + "/10/approval").with(admin()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("PAYMENT200_6"))
                .andExpect(jsonPath("$.result.status").value("APPROVED"))
                .andExpect(jsonPath("$.result.kakaoEmail").value("teacher@sudam.app"));
    }

    @Test
    @DisplayName("관리자가 아니면 서비스의 PAYMENT403_1이 403으로 나간다")
    void 관리자_아님() throws Exception {
        // given
        given(adminPaymentService.approve(ADMIN_ID, 10L)).willThrow(new PaymentException(PaymentErrorCode.NOT_ADMIN));

        // when & then
        mockMvc.perform(post(URL + "/10/approval").with(admin()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.isSuccess").value(false))
                .andExpect(jsonPath("$.code").value("PAYMENT403_1"));
    }

    @Test
    @DisplayName("반려는 본문 없이도 되고 200 · PAYMENT200_7이다")
    void 반려_본문_없음() throws Exception {
        // given
        given(adminPaymentService.reject(ADMIN_ID, 10L, null)).willReturn(processed(PaymentRequestStatus.REJECTED, null));

        // when & then
        mockMvc.perform(post(URL + "/10/rejection").with(admin()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("PAYMENT200_7"))
                .andExpect(jsonPath("$.result.status").value("REJECTED"));
    }

    @Test
    @DisplayName("반려 사유가 200자를 넘으면 400 · COMMON400이고 result.reason에 메시지가 담긴다")
    void 반려_사유_길이() throws Exception {
        // given
        String body = "{\"reason\":\"" + "가".repeat(201) + "\"}";

        // when & then
        mockMvc.perform(post(URL + "/10/rejection").contentType(MediaType.APPLICATION_JSON).content(body).with(admin()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COMMON400"))
                .andExpect(jsonPath("$.result.reason").value("반려 사유는 200자 이내로 입력해 주세요."));
        then(adminPaymentService).should(never()).reject(anyLong(), anyLong(), any());
    }

    @Test
    @DisplayName("목록 size가 100을 넘으면 400 · COMMON400이다")
    void 목록_크기_오류() throws Exception {
        // when & then
        mockMvc.perform(get(URL).param("size", "101").with(admin()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COMMON400"));
        then(adminPaymentService).should(never()).list(anyLong(), any(), anyInt(), anyInt());
    }

    private static RequestPostProcessor admin() {
        CustomOAuth2User principal = new CustomOAuth2User(ADMIN_ID, Role.TEACHER);
        return authentication(new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities()));
    }

    @TestConfiguration
    static class TestSecurityConfig {

        @Bean
        SecurityFilterChain testFilterChain(HttpSecurity http) throws Exception {
            return http
                    .csrf(AbstractHttpConfigurer::disable)
                    .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                    .authorizeHttpRequests(auth -> auth.anyRequest().authenticated())
                    .build();
        }
    }
}
