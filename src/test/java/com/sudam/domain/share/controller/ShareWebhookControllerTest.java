package com.sudam.domain.share.controller;

import com.sudam.domain.share.dto.request.KakaoShareWebhookRequest;
import com.sudam.domain.share.exception.ShareException;
import com.sudam.domain.share.exception.code.ShareErrorCode;
import com.sudam.domain.share.service.ShareWebhookService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.then;
import static org.mockito.BDDMockito.willThrow;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(ShareWebhookController.class)
@Import(ShareWebhookControllerTest.TestSecurityConfig.class)
@DisplayName("ShareWebhookController 카카오 웹훅 바인딩 · 응답 형식")
class ShareWebhookControllerTest {

    private static final String AUTHORIZATION = "KakaoAK admin-key";

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private ShareWebhookService shareWebhookService;

    @Test
    @DisplayName("로그인 없이 카카오 형식 본문을 받으면 200 · SHARE200_2이고 CHAT_TYPE · 문자열 shareId를 바인딩한다")
    void 웹훅_수신() throws Exception {
        // when & then
        mockMvc.perform(post("/webhooks/kakao-share")
                        .header(HttpHeaders.AUTHORIZATION, AUTHORIZATION)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"CHAT_TYPE\": \"MemoChat\", \"HASH_CHAT_ID\": \"abc\", "
                                + "\"TEMPLATE_ID\": 10000, \"shareId\": \"501\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.isSuccess").value(true))
                .andExpect(jsonPath("$.code").value("SHARE200_2"));
        then(shareWebhookService).should()
                .receive(AUTHORIZATION, new KakaoShareWebhookRequest("MemoChat", "abc", 501L));
    }

    @Test
    @DisplayName("어드민 키가 다르면 401 · SHARE401_1 실패 응답이다")
    void 어드민_키_불일치() throws Exception {
        // given
        willThrow(new ShareException(ShareErrorCode.WEBHOOK_UNAUTHORIZED))
                .given(shareWebhookService).receive(eq("KakaoAK wrong"), any());

        // when & then
        mockMvc.perform(post("/webhooks/kakao-share")
                        .header(HttpHeaders.AUTHORIZATION, "KakaoAK wrong")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"CHAT_TYPE\": \"MemoChat\", \"HASH_CHAT_ID\": \"abc\", \"shareId\": 501}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.isSuccess").value(false))
                .andExpect(jsonPath("$.code").value("SHARE401_1"));
    }

    /**
     * 테스트용 보안 설정. 운영 SecurityConfig는 OAuth2 · JWT 빈을 요구해 슬라이스에서 띄울 수 없으므로
     * 같은 규칙(csrf 끔 · STATELESS · /webhooks/** 허용 · 나머지 인증 필요)만 남긴다.
     */
    @TestConfiguration
    static class TestSecurityConfig {

        @Bean
        SecurityFilterChain testFilterChain(HttpSecurity http) throws Exception {
            return http
                    .csrf(AbstractHttpConfigurer::disable)
                    .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                    .authorizeHttpRequests(auth -> auth
                            .requestMatchers("/webhooks/**").permitAll()
                            .anyRequest().authenticated())
                    .build();
        }
    }
}
