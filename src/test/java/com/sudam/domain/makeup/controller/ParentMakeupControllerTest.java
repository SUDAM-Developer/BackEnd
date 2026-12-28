package com.sudam.domain.makeup.controller;

import com.sudam.domain.makeup.dto.request.AnswerMakeupRequest;
import com.sudam.domain.makeup.dto.response.ParentMakeupResponse;
import com.sudam.domain.makeup.enums.MakeupChoice;
import com.sudam.domain.makeup.enums.MakeupRequestStatus;
import com.sudam.domain.makeup.service.ParentMakeupService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

import static org.hamcrest.Matchers.nullValue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.never;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(ParentMakeupController.class)
@Import(ParentMakeupControllerTest.TestSecurityConfig.class)
@DisplayName("ParentMakeupController 학부모 보강 링크 요청 · 응답 형식")
class ParentMakeupControllerTest {

    private static final String URL = "/api/v1/links/mother-token/makeup-requests/41";

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private ParentMakeupService parentMakeupService;

    @Test
    @DisplayName("로그인 없이 토큰으로 열면 200 · MAKEUP200_1이고 후보 시각은 HH:mm, 만료 여부는 isExpired로 내려준다")
    void 보강_링크_열기() throws Exception {
        // given
        given(parentMakeupService.get("mother-token", 41L)).willReturn(response(MakeupRequestStatus.SENT));

        // when & then
        mockMvc.perform(get(URL))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.isSuccess").value(true))
                .andExpect(jsonPath("$.code").value("MAKEUP200_1"))
                .andExpect(jsonPath("$.result.canceledDate").value("2026-10-08"))
                .andExpect(jsonPath("$.result.status").value("SENT"))
                .andExpect(jsonPath("$.result.candidates[0].index").value(0))
                .andExpect(jsonPath("$.result.candidates[0].date").value("2026-10-10"))
                .andExpect(jsonPath("$.result.candidates[0].startTime").value("18:00"))
                .andExpect(jsonPath("$.result.candidates[0].isExpired").value(false))
                .andExpect(jsonPath("$.result.selectedDate").value(nullValue()))
                .andExpect(jsonPath("$.result.selectedStartTime").value(nullValue()));
    }

    @Test
    @DisplayName("후보를 골라 답하면 200 · MAKEUP200_2이고 답변 후 상태를 내려준다")
    void 후보_확정() throws Exception {
        // given
        given(parentMakeupService.answer("mother-token", 41L, new AnswerMakeupRequest(MakeupChoice.CANDIDATE, 0)))
                .willReturn(response(MakeupRequestStatus.SELECTED));

        // when & then
        mockMvc.perform(put(URL + "/answer")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{ \"choice\": \"CANDIDATE\", \"candidateIndex\": 0 }"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.isSuccess").value(true))
                .andExpect(jsonPath("$.code").value("MAKEUP200_2"))
                .andExpect(jsonPath("$.result.status").value("SELECTED"))
                .andExpect(jsonPath("$.result.selectedDate").value("2026-10-10"))
                .andExpect(jsonPath("$.result.selectedStartTime").value("18:00"));
    }

    @Test
    @DisplayName("CANDIDATE인데 candidateIndex가 없으면 400 · COMMON400이고 result에 필드별 메시지를 담는다")
    void 후보_순번_없이_확정() throws Exception {
        // when & then
        mockMvc.perform(put(URL + "/answer")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{ \"choice\": \"CANDIDATE\" }"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.isSuccess").value(false))
                .andExpect(jsonPath("$.code").value("COMMON400"))
                .andExpect(jsonPath("$.result.candidateIndexPresent").value("고른 후보(candidateIndex)를 함께 보내 주세요."));
        then(parentMakeupService).should(never()).answer(any(), any(), any());
    }

    @Test
    @DisplayName("choice가 없으면 400 · COMMON400이고 result에 필드별 메시지를 담는다")
    void 답변_없음() throws Exception {
        // when & then
        mockMvc.perform(put(URL + "/answer")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.isSuccess").value(false))
                .andExpect(jsonPath("$.code").value("COMMON400"))
                .andExpect(jsonPath("$.result.choice").value("답변을 골라 주세요."));
    }

    private static ParentMakeupResponse response(MakeupRequestStatus status) {
        boolean selected = status == MakeupRequestStatus.SELECTED;
        return new ParentMakeupResponse(LocalDate.of(2026, 10, 8), status, List.of(
                new ParentMakeupResponse.Candidate(0, LocalDate.of(2026, 10, 10), LocalTime.of(18, 0), false)),
                selected ? LocalDate.of(2026, 10, 10) : null, selected ? LocalTime.of(18, 0) : null);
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
