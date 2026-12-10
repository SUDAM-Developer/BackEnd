package com.sudam.domain.session.controller;

import com.sudam.domain.session.dto.response.CancelSessionResponse;
import com.sudam.domain.session.enums.CancelReason;
import com.sudam.domain.session.service.LessonRef;
import com.sudam.domain.session.service.SessionCancelService;
import com.sudam.domain.settlement.dto.SettlementResult;
import com.sudam.domain.user.enums.Role;
import com.sudam.global.security.oauth2.CustomOAuth2User;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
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

import java.time.LocalDate;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.never;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(SessionCancellationController.class)
@Import(SessionCancellationControllerTest.TestSecurityConfig.class)
@DisplayName("SessionCancellationController 요청 바인딩 · 응답 형식")
class SessionCancellationControllerTest {

    private static final Long TEACHER_ID = 1L;

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean private SessionCancelService sessionCancelService;

    @Test
    @DisplayName("휴강 저장은 201 · SESSION201_1이고 응답 키는 명세 이름 그대로다")
    void 휴강_저장() throws Exception {
        // given
        given(sessionCancelService.cancel(TEACHER_ID, 10L, LessonRef.ofSchedule(31L, LocalDate.of(2026, 10, 14)),
                CancelReason.TEACHER))
                .willReturn(new CancelSessionResponse(501L, CancelReason.TEACHER, false, 3, 8, true,
                        SettlementResult.notSettled()));
        String body = """
                { "scheduleId": 31, "originalDate": "2026-10-14", "cancelReason": "TEACHER" }
                """;

        // when & then
        mockMvc.perform(post("/api/v1/tutorings/10/cancellations")
                        .contentType(MediaType.APPLICATION_JSON).content(body).with(teacher()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.isSuccess").value(true))
                .andExpect(jsonPath("$.code").value("SESSION201_1"))
                .andExpect(jsonPath("$.result.sessionId").value(501))
                .andExpect(jsonPath("$.result.cancelReason").value("TEACHER"))
                .andExpect(jsonPath("$.result.isRecognized").value(false))
                .andExpect(jsonPath("$.result.recognizedCount").value(3))
                .andExpect(jsonPath("$.result.settlementSessionCount").value(8))
                .andExpect(jsonPath("$.result.canRequestMakeup").value(true))
                .andExpect(jsonPath("$.result.settlement.settled").value(false))
                .andExpect(jsonPath("$.result.settlement.reportId").isEmpty());
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = {
            "{ \"sessionId\": 501, \"scheduleId\": 31, \"originalDate\": \"2026-10-14\", \"cancelReason\": \"TEACHER\" }",
            "{ \"scheduleId\": 31, \"cancelReason\": \"TEACHER\" }",
            "{ \"cancelReason\": \"TEACHER\" }"
    })
    @DisplayName("회차 지정 방식 조합이 틀리면 400 · COMMON400이고 result.lessonRef에 메시지가 담긴다")
    void 회차_지정_조합_오류(String body) throws Exception {
        // when & then
        mockMvc.perform(post("/api/v1/tutorings/10/cancellations")
                        .contentType(MediaType.APPLICATION_JSON).content(body).with(teacher()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.isSuccess").value(false))
                .andExpect(jsonPath("$.code").value("COMMON400"))
                .andExpect(jsonPath("$.result.lessonRef").value("sessionId 또는 (scheduleId, originalDate) 중 하나만 보내 주세요."));
        then(sessionCancelService).should(never()).cancel(anyLong(), anyLong(), any(), any());
    }

    @Test
    @DisplayName("cancelReason이 없으면 400 · COMMON400이고 result.cancelReason에 메시지가 담긴다")
    void 사유_누락() throws Exception {
        // when & then
        mockMvc.perform(post("/api/v1/tutorings/10/cancellations")
                        .contentType(MediaType.APPLICATION_JSON).content("{ \"sessionId\": 501 }").with(teacher()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COMMON400"))
                .andExpect(jsonPath("$.result.cancelReason").value("휴강 사유를 선택해 주세요."));
        then(sessionCancelService).should(never()).cancel(anyLong(), anyLong(), any(), any());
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
