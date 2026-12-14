package com.sudam.domain.session.controller;

import com.sudam.domain.session.dto.response.TimeChangeOptionsResponse;
import com.sudam.domain.session.dto.response.TimeChangeResponse;
import com.sudam.domain.session.enums.TimeChangeStatus;
import com.sudam.domain.session.exception.SessionException;
import com.sudam.domain.session.exception.code.SessionErrorCode;
import com.sudam.domain.session.service.LessonRef;
import com.sudam.domain.session.service.SessionTimeChangeService;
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

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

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

@WebMvcTest(SessionTimeChangeController.class)
@Import(SessionTimeChangeControllerTest.TestSecurityConfig.class)
@DisplayName("SessionTimeChangeController 요청 바인딩 · 응답 형식")
class SessionTimeChangeControllerTest {

    private static final Long TEACHER_ID = 1L;
    private static final LocalDate DATE = LocalDate.of(2026, 12, 16);

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean private SessionTimeChangeService timeChangeService;

    private static TimeChangeResponse response(TimeChangeStatus status) {
        return new TimeChangeResponse(90L, status == TimeChangeStatus.APPLIED ? 600L : null, DATE,
                LocalTime.of(18, 0), LocalTime.of(19, 30), LocalTime.of(19, 0), LocalTime.of(20, 30), status);
    }

    @Test
    @DisplayName("시간 칩은 SESSION200_1이고 시각은 HH:mm이다")
    void 칩() throws Exception {
        // given
        given(timeChangeService.options(TEACHER_ID, 31L, LessonRef.ofSchedule(7L, DATE))).willReturn(
                new TimeChangeOptionsResponse(DATE, LocalTime.of(18, 0), LocalTime.of(19, 30), List.of("16:30", "19:00"),
                        true));

        // when & then
        mockMvc.perform(get("/api/v1/tutorings/31/time-change-options")
                        .param("scheduleId", "7").param("originalDate", "2026-12-16").with(teacher()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("SESSION200_1"))
                .andExpect(jsonPath("$.result.startTime").value("18:00"))
                .andExpect(jsonPath("$.result.options[1]").value("19:00"))
                .andExpect(jsonPath("$.result.hasAcceptedParent").value(true));
    }

    @Test
    @DisplayName("회차를 하나로 고르지 않으면 칩 조회는 400이다")
    void 칩_회차_없음() throws Exception {
        mockMvc.perform(get("/api/v1/tutorings/31/time-change-options").param("scheduleId", "7").with(teacher()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COMMON400"));
    }

    @Test
    @DisplayName("요청은 201 · SESSION201_2이고, 회차 참조 · 시각이 없으면 400이다")
    void 요청() throws Exception {
        // given
        given(timeChangeService.request(TEACHER_ID, 31L, LessonRef.ofSchedule(7L, DATE), LocalTime.of(19, 0)))
                .willReturn(response(TimeChangeStatus.REQUESTED));

        // when & then
        mockMvc.perform(post("/api/v1/tutorings/31/time-changes").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"scheduleId\":7,\"originalDate\":\"2026-12-16\",\"startTime\":\"19:00\"}")
                        .with(teacher()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.code").value("SESSION201_2"))
                .andExpect(jsonPath("$.result.timeChangeId").value(90))
                .andExpect(jsonPath("$.result.afterStartTime").value("19:00"))
                .andExpect(jsonPath("$.result.status").value("REQUESTED"));
        mockMvc.perform(post("/api/v1/tutorings/31/time-changes").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"sessionId\":5,\"scheduleId\":7,\"originalDate\":\"2026-12-16\"}")
                        .with(teacher()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.result.lessonRef").exists())
                .andExpect(jsonPath("$.result.startTime").exists());
    }

    @Test
    @DisplayName("겹치면 409 · SESSION409_5")
    void 겹침() throws Exception {
        // given
        given(timeChangeService.request(TEACHER_ID, 31L, LessonRef.ofSession(5L), LocalTime.of(19, 0)))
                .willThrow(new SessionException(SessionErrorCode.CHANGE_TIME_TAKEN));

        // when & then
        mockMvc.perform(post("/api/v1/tutorings/31/time-changes").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"sessionId\":5,\"startTime\":\"19:00\"}").with(teacher()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("SESSION409_5"));
    }

    @Test
    @DisplayName("반영은 SESSION200_2이고 바뀐 회차 ID를 준다")
    void 반영() throws Exception {
        // given
        given(timeChangeService.apply(TEACHER_ID, 90L)).willReturn(response(TimeChangeStatus.APPLIED));

        // when & then
        mockMvc.perform(post("/api/v1/time-changes/90/apply").with(teacher()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("SESSION200_2"))
                .andExpect(jsonPath("$.result.sessionId").value(600))
                .andExpect(jsonPath("$.result.status").value("APPLIED"));
        then(timeChangeService).should(never()).request(anyLong(), anyLong(), any(), any());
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
