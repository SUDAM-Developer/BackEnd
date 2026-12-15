package com.sudam.domain.payment.controller;

import com.sudam.domain.payment.dto.response.PaymentRequestResponse;
import com.sudam.domain.payment.enums.PaymentProduct;
import com.sudam.domain.payment.enums.PaymentRequestStatus;
import com.sudam.domain.payment.service.PaymentRequestResult;
import com.sudam.domain.payment.service.PaymentRequestService;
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
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.never;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(PaymentRequestController.class)
@Import(PaymentRequestControllerTest.TestSecurityConfig.class)
@DisplayName("PaymentRequestController 요청 바인딩 · 응답 형식")
class PaymentRequestControllerTest {

    private static final Long TEACHER_ID = 1L;
    private static final String URL = "/api/v1/payment-requests";

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean private PaymentRequestService paymentRequestService;

    private static PaymentRequestResponse pending() {
        return new PaymentRequestResponse(50L, PaymentProduct.BUNDLE, "소개서 전문 + 커리큘럼", 12900, "한서윤",
                PaymentRequestStatus.PENDING, LocalDateTime.of(2026, 12, 14, 14, 10), null, null);
    }

    @Test
    @DisplayName("새 결제 요청은 201 · PAYMENT201_1이다")
    void 새_요청() throws Exception {
        // given
        given(paymentRequestService.request(TEACHER_ID, PaymentProduct.BUNDLE, null, null))
                .willReturn(new PaymentRequestResult(pending(), true));

        // when & then
        mockMvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON).content("{\"product\":\"BUNDLE\"}")
                        .with(teacher()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.isSuccess").value(true))
                .andExpect(jsonPath("$.code").value("PAYMENT201_1"))
                .andExpect(jsonPath("$.result.paymentRequestId").value(50))
                .andExpect(jsonPath("$.result.status").value("PENDING"))
                .andExpect(jsonPath("$.result.requestedAt").value("2026-12-14T14:10:00"));
    }

    @Test
    @DisplayName("같은 상품이 이미 승인 대기면 200 · PAYMENT200_2로 기존 요청을 준다")
    void 이미_요청함() throws Exception {
        // given
        given(paymentRequestService.request(TEACHER_ID, PaymentProduct.BUNDLE, null, null))
                .willReturn(new PaymentRequestResult(pending(), false));

        // when & then
        mockMvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON).content("{\"product\":\"BUNDLE\"}")
                        .with(teacher()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("PAYMENT200_2"))
                .andExpect(jsonPath("$.result.paymentRequestId").value(50));
    }

    @Test
    @DisplayName("상품이 없으면 400 · COMMON400이고 result.product에 메시지가 담긴다")
    void 상품_누락() throws Exception {
        // when & then
        mockMvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON).content("{}").with(teacher()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.isSuccess").value(false))
                .andExpect(jsonPath("$.code").value("COMMON400"))
                .andExpect(jsonPath("$.result.product").value("상품을 선택해 주세요."));
        then(paymentRequestService).should(never()).request(anyLong(), any(), any(), any());
    }

    @Test
    @DisplayName("결제 안내의 product가 없는 상품이면 400 · COMMON400이다")
    void 안내_상품_오류() throws Exception {
        // when & then
        mockMvc.perform(get(URL + "/checkout").param("product", "PREMIUM").with(teacher()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COMMON400"));
        then(paymentRequestService).should(never()).checkout(anyLong(), any());
    }

    private static RequestPostProcessor teacher() {
        CustomOAuth2User principal = new CustomOAuth2User(TEACHER_ID, Role.TEACHER);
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
