package com.sudam.domain.onboarding.controller;

import com.sudam.domain.onboarding.dto.response.OnboardingResponse;
import com.sudam.domain.onboarding.enums.OnboardingScreen;
import com.sudam.domain.onboarding.exception.OnboardingException;
import com.sudam.domain.onboarding.exception.code.OnboardingErrorCode;
import com.sudam.domain.onboarding.service.OnboardingService;
import com.sudam.domain.user.enums.OnboardingStage;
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

import java.util.List;

import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.never;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(OnboardingController.class)
@Import(OnboardingControllerTest.TestSecurityConfig.class)
@DisplayName("OnboardingController 요청 바인딩 · 응답 형식")
class OnboardingControllerTest {

    private static final Long TEACHER_ID = 1L;

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean private OnboardingService onboardingService;

    private static OnboardingResponse preparing() {
        List<OnboardingResponse.Step> steps = List.of(
                new OnboardingResponse.Step(1, false, true, "무료 진단과 미리보기부터",
                        OnboardingResponse.Target.of(OnboardingScreen.INTRO_INPUT)),
                new OnboardingResponse.Step(2, false, false, "학생을 찾으면 상담에서 들은 내용으로",
                        OnboardingResponse.Target.of(OnboardingScreen.STUDENT_INFO)));
        return new OnboardingResponse(OnboardingStage.PREPARING, true,
                new OnboardingResponse.Card(0, false, steps), null, null);
    }

    @Test
    @DisplayName("단계 선택은 USER200_5이고 온보딩 상태를 돌려준다. 단계가 없으면 400")
    void 단계_선택() throws Exception {
        // given
        given(onboardingService.chooseStage(TEACHER_ID, OnboardingStage.PREPARING)).willReturn(preparing());

        // when & then
        mockMvc.perform(put("/api/v1/users/me/onboarding-stage").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"stage\":\"PREPARING\"}").with(teacher()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("USER200_5"))
                .andExpect(jsonPath("$.result.tabsLocked").value(true))
                .andExpect(jsonPath("$.result.card.steps[0].target.screen").value("INTRO_INPUT"))
                .andExpect(jsonPath("$.result.card.steps[0].target.consultStudentId").doesNotExist());
        mockMvc.perform(put("/api/v1/users/me/onboarding-stage").contentType(MediaType.APPLICATION_JSON)
                        .content("{}").with(teacher()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.result.stage").exists());
    }

    @Test
    @DisplayName("조회는 ONBOARDING200_1이다")
    void 조회() throws Exception {
        // given
        given(onboardingService.get(TEACHER_ID)).willReturn(preparing());

        // when & then
        mockMvc.perform(get("/api/v1/onboarding").with(teacher()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("ONBOARDING200_1"))
                .andExpect(jsonPath("$.result.stage").value("PREPARING"))
                .andExpect(jsonPath("$.result.card.completedCount").value(0))
                .andExpect(jsonPath("$.result.card.steps[0].highlight").value(true));
    }

    @Test
    @DisplayName("숨기기는 true만 받고, 네 단계 전이면 409 · ONBOARDING409_1")
    void 숨기기() throws Exception {
        // given
        given(onboardingService.hidePrepCard(TEACHER_ID))
                .willThrow(new OnboardingException(OnboardingErrorCode.PREP_NOT_COMPLETED));

        // when & then
        mockMvc.perform(patch("/api/v1/onboarding").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"cardHidden\":true}").with(teacher()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ONBOARDING409_1"));
        mockMvc.perform(patch("/api/v1/onboarding").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"cardHidden\":false}").with(teacher()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.result.cardHidden").exists());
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
