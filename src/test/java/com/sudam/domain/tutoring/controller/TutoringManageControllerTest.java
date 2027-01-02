package com.sudam.domain.tutoring.controller;

import com.sudam.domain.tutoring.service.TextbookService;
import com.sudam.domain.tutoring.service.TutoringParticipantService;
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
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.never;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(TutoringManageController.class)
@Import(TutoringManageControllerTest.TestSecurityConfig.class)
@DisplayName("TutoringManageController 학부모 번호 수정 요청 검증 · 응답 형식")
class TutoringManageControllerTest {

    private static final Long TEACHER_ID = 1L;

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private TextbookService textbookService;

    @MockitoBean
    private TutoringParticipantService tutoringParticipantService;

    @Test
    @DisplayName("학부모 번호 수정은 200 · TUTORING200_15이고 하이픈을 지운 번호로 바꾼다")
    void 학부모_번호_수정() throws Exception {
        // when & then
        mockMvc.perform(put("/api/v1/tutorings/31/participants/41/phone").with(teacher())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"phone\": \"010-0000-0009\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.isSuccess").value(true))
                .andExpect(jsonPath("$.code").value("TUTORING200_15"));
        then(tutoringParticipantService).should().changeParentPhone(TEACHER_ID, 31L, 41L, "01000000009");
    }

    @Test
    @DisplayName("번호 형식이 다르면 400 · COMMON400이고 result에 필드별 메시지가 담긴다")
    void 번호_형식_오류() throws Exception {
        // when & then
        mockMvc.perform(put("/api/v1/tutorings/31/participants/41/phone").with(teacher())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"phone\": \"02-123-4567\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COMMON400"))
                .andExpect(jsonPath("$.result.phone").value("학부모 번호를 확인해 주세요."));
        then(tutoringParticipantService).should(never()).changeParentPhone(any(), any(), any(), any());
    }

    // 운영 principal과 같은 CustomOAuth2User(userId, Role)를 SecurityContext에 넣는다 (security-convention.md).
    private static RequestPostProcessor teacher() {
        CustomOAuth2User principal = new CustomOAuth2User(TEACHER_ID, Role.TEACHER);
        return authentication(new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities()));
    }

    // 테스트용 보안 설정. 운영 SecurityConfig는 OAuth2 · JWT 빈을 요구해 슬라이스에서 띄울 수 없으므로 같은 규칙만 남긴다.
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
