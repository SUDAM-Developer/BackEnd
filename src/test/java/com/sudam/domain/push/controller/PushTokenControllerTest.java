package com.sudam.domain.push.controller;

import com.sudam.domain.push.service.PushTokenService;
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

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(PushTokenController.class)
@Import(PushTokenControllerTest.TestSecurityConfig.class)
@DisplayName("PushTokenController 응답 형식")
class PushTokenControllerTest {

    private static final Long TEACHER_ID = 1L;

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private PushTokenService pushTokenService;

    @Test
    @DisplayName("토큰 저장은 200 · PUSH200_1이고 로그인한 선생님의 토큰으로 저장한다")
    void 토큰_저장() throws Exception {
        // when & then
        mockMvc.perform(post("/api/v1/push-tokens").with(teacher())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"token\":\"token-a\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.isSuccess").value(true))
                .andExpect(jsonPath("$.code").value("PUSH200_1"))
                .andExpect(jsonPath("$.result").isEmpty());
        verify(pushTokenService).register(TEACHER_ID, "token-a");
    }

    @Test
    @DisplayName("토큰 해제는 200 · PUSH200_2이고 본문의 토큰만 해제한다")
    void 토큰_해제() throws Exception {
        // when & then
        mockMvc.perform(delete("/api/v1/push-tokens").with(teacher())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"token\":\"token-a\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.isSuccess").value(true))
                .andExpect(jsonPath("$.code").value("PUSH200_2"));
        verify(pushTokenService).revoke(TEACHER_ID, "token-a");
    }

    @Test
    @DisplayName("토큰이 비어 있으면 400 · COMMON400이고 result에 필드 메시지를 담는다")
    void 빈_토큰() throws Exception {
        // when & then
        mockMvc.perform(post("/api/v1/push-tokens").with(teacher())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"token\":\" \"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.isSuccess").value(false))
                .andExpect(jsonPath("$.code").value("COMMON400"))
                .andExpect(jsonPath("$.result.token").value("푸시 토큰을 보내 주세요."));
        verify(pushTokenService, never()).register(anyLong(), any());
    }

    private static RequestPostProcessor teacher() {
        CustomOAuth2User principal = new CustomOAuth2User(TEACHER_ID, Role.TEACHER);
        return authentication(new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities()));
    }

    /**
     * 테스트용 보안 설정. 운영 SecurityConfig는 OAuth2 · JWT 빈을 요구해 슬라이스에서 띄울 수 없으므로
     * 같은 규칙(csrf 끔 · STATELESS · 인증 필요)만 남긴다.
     */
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
