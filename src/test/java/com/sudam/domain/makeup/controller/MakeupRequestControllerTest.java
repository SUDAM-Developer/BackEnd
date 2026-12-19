package com.sudam.domain.makeup.controller;

import com.sudam.domain.makeup.dto.request.CreateMakeupRequest.CandidateRequest;
import com.sudam.domain.makeup.dto.response.CreateMakeupResponse;
import com.sudam.domain.makeup.service.MakeupRequestService;
import com.sudam.domain.session.service.LessonRef;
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
import java.time.LocalTime;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.never;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(MakeupRequestController.class)
@Import(MakeupRequestControllerTest.TestSecurityConfig.class)
@DisplayName("MakeupRequestController 요청 바인딩 · 응답 형식")
class MakeupRequestControllerTest {

    private static final Long TEACHER_ID = 1L;
    private static final String URL = "/api/v1/tutorings/10/makeup-requests";

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean private MakeupRequestService makeupRequestService;

    @Test
    @DisplayName("보강 요청은 201 · MAKEUP201_1이고 후보 시각은 HH:mm으로 받는다")
    void 보강_요청() throws Exception {
        // given
        given(makeupRequestService.create(TEACHER_ID, 10L, LessonRef.ofSchedule(31L, LocalDate.of(2026, 10, 14)),
                List.of(new CandidateRequest(LocalDate.of(2026, 10, 20), LocalTime.of(18, 30)))))
                .willReturn(new CreateMakeupResponse(900L, 501L));
        String body = """
                {
                  "scheduleId": 31, "originalDate": "2026-10-14",
                  "candidates": [ { "date": "2026-10-20", "startTime": "18:30" } ]
                }
                """;

        // when & then
        mockMvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON).content(body).with(teacher()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.isSuccess").value(true))
                .andExpect(jsonPath("$.code").value("MAKEUP201_1"))
                .andExpect(jsonPath("$.result.makeupRequestId").value(900))
                .andExpect(jsonPath("$.result.canceledSessionId").value(501));
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = {
            "{ \"sessionId\": 501, \"candidates\": [] }",
            "{ \"sessionId\": 501 }",
            "{ \"sessionId\": 501, \"candidates\": [ {\"date\":\"2026-10-20\",\"startTime\":\"18:00\"}, {\"date\":\"2026-10-21\",\"startTime\":\"18:00\"}, {\"date\":\"2026-10-22\",\"startTime\":\"18:00\"}, {\"date\":\"2026-10-23\",\"startTime\":\"18:00\"} ] }"
    })
    @DisplayName("후보가 없거나 4개 이상이면 400 · COMMON400이고 result.candidates에 메시지가 담긴다")
    void 후보_개수_오류(String body) throws Exception {
        // when & then
        mockMvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON).content(body).with(teacher()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.isSuccess").value(false))
                .andExpect(jsonPath("$.code").value("COMMON400"))
                .andExpect(jsonPath("$.result.candidates").exists());
        then(makeupRequestService).should(never()).create(anyLong(), anyLong(), any(), any());
    }

    @Test
    @DisplayName("회차 지정 방식 조합이 틀리면 400 · COMMON400이고 result.lessonRef에 메시지가 담긴다")
    void 회차_지정_조합_오류() throws Exception {
        // given
        String body = """
                { "sessionId": 501, "scheduleId": 31, "candidates": [ { "date": "2026-10-20", "startTime": "18:00" } ] }
                """;

        // when & then
        mockMvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON).content(body).with(teacher()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COMMON400"))
                .andExpect(jsonPath("$.result.lessonRef").value("sessionId 또는 (scheduleId, originalDate) 중 하나만 보내 주세요."));
        then(makeupRequestService).should(never()).create(anyLong(), anyLong(), any(), any());
    }

    @Test
    @DisplayName("후보 시각이 없으면 400 · COMMON400이고 result에 그 후보 필드 메시지가 담긴다")
    void 후보_시각_누락() throws Exception {
        // given
        String body = """
                { "sessionId": 501, "candidates": [ { "date": "2026-10-20" } ] }
                """;

        // when & then
        mockMvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON).content(body).with(teacher()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COMMON400"))
                .andExpect(jsonPath("$.result['candidates[0].startTime']").value("후보 시각을 골라 주세요."));
    }

    @Test
    @DisplayName("후보 시각 형식이 HH:mm이 아니면 400 · COMMON400이고 서비스를 부르지 않는다")
    void 후보_시각_형식_오류() throws Exception {
        // given
        String body = """
                { "sessionId": 501, "candidates": [ { "date": "2026-10-20", "startTime": "6pm" } ] }
                """;

        // when & then
        mockMvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON).content(body).with(teacher()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COMMON400"));
        then(makeupRequestService).should(never()).create(anyLong(), anyLong(), any(), any());
    }

    @Test
    @DisplayName("후보 다시 보내기는 200 · MAKEUP200_3이고 result가 없다")
    void 후보_다시_보내기() throws Exception {
        // given
        String body = """
                { "candidates": [ { "date": "2026-10-20", "startTime": "18:30" } ] }
                """;

        // when & then
        mockMvc.perform(put(URL + "/900/candidates").contentType(MediaType.APPLICATION_JSON).content(body)
                        .with(teacher()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.isSuccess").value(true))
                .andExpect(jsonPath("$.code").value("MAKEUP200_3"))
                .andExpect(jsonPath("$.result").doesNotExist());
        then(makeupRequestService).should().resend(TEACHER_ID, 10L, 900L,
                List.of(new CandidateRequest(LocalDate.of(2026, 10, 20), LocalTime.of(18, 30))));
    }

    @Test
    @DisplayName("다시 보낼 후보가 없으면 400 · COMMON400이고 result.candidates에 메시지가 담긴다")
    void 후보_다시_보내기_개수_오류() throws Exception {
        // when & then
        mockMvc.perform(put(URL + "/900/candidates").contentType(MediaType.APPLICATION_JSON)
                        .content("{ \"candidates\": [] }").with(teacher()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COMMON400"))
                .andExpect(jsonPath("$.result.candidates").value("보강 후보는 1~3개 골라 주세요."));
        then(makeupRequestService).should(never()).resend(anyLong(), anyLong(), anyLong(), any());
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
