package com.sudam.domain.tutoring.controller;

import com.sudam.domain.tutoring.service.BankService;
import com.sudam.domain.user.enums.Role;
import com.sudam.global.idempotency.InMemoryIdempotencyStore;
import com.sudam.global.security.oauth2.CustomOAuth2User;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import static org.hamcrest.Matchers.hasSize;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// 목록은 enum 그대로라 서비스를 목으로 바꾸지 않고 실제 빈을 올려 응답 내용까지 확인한다.
@WebMvcTest(BankController.class)
@Import({BankService.class, BankControllerTest.TestSecurityConfig.class})
@DisplayName("BankController 은행 목록 응답")
class BankControllerTest {

    private static final String URL = "/api/v1/banks";

    @Autowired
    private MockMvc mockMvc;

    @Test
    @DisplayName("은행 목록은 200 · TUTORING200_3과 24곳의 code · name을 목록 순서대로 돌려준다")
    void 은행_목록_200() throws Exception {
        mockMvc.perform(get(URL).with(teacher()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.isSuccess").value(true))
                .andExpect(jsonPath("$.code").value("TUTORING200_3"))
                .andExpect(jsonPath("$.result.banks", hasSize(24)))
                .andExpect(jsonPath("$.result.banks[0].code").value("004"))
                .andExpect(jsonPath("$.result.banks[0].name").value("국민"))
                .andExpect(jsonPath("$.result.banks[2].code").value("020"))
                .andExpect(jsonPath("$.result.banks[2].name").value("우리"));
    }

    @Test
    @DisplayName("인증 없이 요청하면 401이다")
    void 미인증_401() throws Exception {
        mockMvc.perform(get(URL))
                .andExpect(status().isUnauthorized());
    }

    private static RequestPostProcessor teacher() {
        CustomOAuth2User principal = new CustomOAuth2User(1L, Role.TEACHER);
        return authentication(new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities()));
    }

    /** 테스트용 보안 설정. 같은 규칙(csrf 끔 · STATELESS · 인증 필요)만 남기고 미인증은 401로 돌려준다. */
    @TestConfiguration
    static class TestSecurityConfig {

        @Bean
        SecurityFilterChain testFilterChain(HttpSecurity http) throws Exception {
            return http
                    .csrf(AbstractHttpConfigurer::disable)
                    .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                    .exceptionHandling(e -> e.authenticationEntryPoint(
                            (req, res, ex) -> res.setStatus(HttpStatus.UNAUTHORIZED.value())))
                    .authorizeHttpRequests(auth -> auth.anyRequest().authenticated())
                    .build();
        }

        // 멱등 인터셉터가 WebMvcConfig에 등록돼 있어 슬라이스에도 저장소 빈이 필요하다.
        @Bean
        InMemoryIdempotencyStore idempotencyStore() {
            return new InMemoryIdempotencyStore();
        }
    }
}
