package com.sudam.domain.invoice.controller;

import com.sudam.domain.invoice.dto.response.ParentInvoiceResponse;
import com.sudam.domain.invoice.enums.InvoiceStatus;
import com.sudam.domain.invoice.exception.InvoiceException;
import com.sudam.domain.invoice.exception.code.InvoiceErrorCode;
import com.sudam.domain.invoice.service.ParentInvoiceService;
import com.sudam.domain.participant.exception.ParticipantException;
import com.sudam.domain.participant.exception.code.ParticipantErrorCode;
import com.sudam.domain.tutoring.enums.PaymentTiming;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDateTime;

import static org.mockito.BDDMockito.given;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(ParentInvoiceController.class)
@Import(ParentInvoiceControllerTest.TestSecurityConfig.class)
@DisplayName("ParentInvoiceController 학부모 교육비 링크 응답 형식")
class ParentInvoiceControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private ParentInvoiceService parentInvoiceService;

    @Test
    @DisplayName("로그인 없이 토큰으로 열면 200 · INVOICE200_5이고 교육비 · 전체 계좌번호 · 입금 상태를 내려준다")
    void 교육비_열기() throws Exception {
        // given
        given(parentInvoiceService.get("mother-token", 301L)).willReturn(response(InvoiceStatus.PENDING, null));

        // when & then
        mockMvc.perform(get("/api/v1/links/mother-token/invoices/301"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.isSuccess").value(true))
                .andExpect(jsonPath("$.code").value("INVOICE200_5"))
                .andExpect(jsonPath("$.result.invoiceId").value(301))
                .andExpect(jsonPath("$.result.invoiceName").value("다음 8회차"))
                .andExpect(jsonPath("$.result.amount").value(360000))
                .andExpect(jsonPath("$.result.paymentTiming").value("PREPAID"))
                .andExpect(jsonPath("$.result.settlementSessionCount").value(8))
                .andExpect(jsonPath("$.result.status").value("PENDING"))
                .andExpect(jsonPath("$.result.balance").value(360000))
                .andExpect(jsonPath("$.result.account.accountNumber").value("12345678901492"))
                .andExpect(jsonPath("$.result.account.accountHolder").value("한서윤"));
    }

    @Test
    @DisplayName("[입금했어요]는 로그인 없이 200 · INVOICE200_6이고 확인 대기 상태 · 요청 시각을 내려준다")
    void 입금했어요() throws Exception {
        // given
        given(parentInvoiceService.requestConfirm("mother-token", 301L)).willReturn(
                response(InvoiceStatus.CONFIRM_REQUESTED, LocalDateTime.of(2026, 12, 14, 21, 5)));

        // when & then
        mockMvc.perform(post("/api/v1/links/mother-token/invoices/301/confirm-requests"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.isSuccess").value(true))
                .andExpect(jsonPath("$.code").value("INVOICE200_6"))
                .andExpect(jsonPath("$.result.status").value("CONFIRM_REQUESTED"))
                .andExpect(jsonPath("$.result.confirmRequestedAt").value("2026-12-14T21:05:00"));
    }

    @Test
    @DisplayName("링크가 올바르지 않으면 404 · PARTICIPANT404_1 실패 응답이다")
    void 잘못된_링크() throws Exception {
        // given
        given(parentInvoiceService.get("expired-token", 301L))
                .willThrow(new ParticipantException(ParticipantErrorCode.LINK_NOT_FOUND));

        // when & then
        mockMvc.perform(get("/api/v1/links/expired-token/invoices/301"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.isSuccess").value(false))
                .andExpect(jsonPath("$.code").value("PARTICIPANT404_1"));
    }

    @Test
    @DisplayName("다른 과외 · 취소된 청구면 404 · INVOICE404_1 실패 응답이다")
    void 없는_청구() throws Exception {
        // given
        given(parentInvoiceService.get("mother-token", 999L))
                .willThrow(new InvoiceException(InvoiceErrorCode.INVOICE_NOT_FOUND));

        // when & then
        mockMvc.perform(get("/api/v1/links/mother-token/invoices/999"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.isSuccess").value(false))
                .andExpect(jsonPath("$.code").value("INVOICE404_1"));
    }

    @Test
    @DisplayName("이미 확인 대기 · 입금 완료면 [입금했어요]는 409 · INVOICE409_5 실패 응답이다")
    void 요청할_수_없는_상태() throws Exception {
        // given
        given(parentInvoiceService.requestConfirm("mother-token", 301L))
                .willThrow(new InvoiceException(InvoiceErrorCode.CONFIRM_NOT_REQUESTABLE));

        // when & then
        mockMvc.perform(post("/api/v1/links/mother-token/invoices/301/confirm-requests"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.isSuccess").value(false))
                .andExpect(jsonPath("$.code").value("INVOICE409_5"));
    }

    @Test
    @DisplayName("invoiceId가 숫자가 아니면 400 · COMMON400이다")
    void 잘못된_청구_ID() throws Exception {
        mockMvc.perform(get("/api/v1/links/mother-token/invoices/abc"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COMMON400"));
    }

    private ParentInvoiceResponse response(InvoiceStatus status, LocalDateTime confirmRequestedAt) {
        return new ParentInvoiceResponse(301L, "다음 8회차", "윤서아", "한서윤", 360_000, PaymentTiming.PREPAID, 8,
                null, status, 0, 360_000, 0, confirmRequestedAt,
                new ParentInvoiceResponse.Account("004", "국민은행", "12345678901492", "한서윤"));
    }

    /**
     * 테스트용 보안 설정. 운영 SecurityConfig는 OAuth2 · JWT 빈을 요구해 슬라이스에서 띄울 수 없으므로,
     * 운영과 같이 /api/v1/links/**만 열고 나머지는 인증을 요구한다.
     */
    @TestConfiguration
    static class TestSecurityConfig {

        @Bean
        SecurityFilterChain testFilterChain(HttpSecurity http) throws Exception {
            return http
                    .csrf(AbstractHttpConfigurer::disable)
                    .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                    .authorizeHttpRequests(auth -> auth
                            .requestMatchers("/api/v1/links/**").permitAll()
                            .anyRequest().authenticated())
                    .build();
        }
    }
}
