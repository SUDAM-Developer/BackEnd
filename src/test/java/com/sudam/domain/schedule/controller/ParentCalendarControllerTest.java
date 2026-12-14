package com.sudam.domain.schedule.controller;

import com.sudam.domain.participant.exception.ParticipantException;
import com.sudam.domain.participant.exception.code.ParticipantErrorCode;
import com.sudam.domain.schedule.dto.response.CalendarSubscriptionResponse;
import com.sudam.domain.schedule.service.CalendarSubscriptionService;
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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(ParentCalendarController.class)
@Import(ParentCalendarControllerTest.TestSecurityConfig.class)
@DisplayName("ParentCalendarController 학부모 캘린더 구독 주소 응답 형식")
class ParentCalendarControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private CalendarSubscriptionService calendarSubscriptionService;

    @Test
    @DisplayName("로그인 없이 링크 토큰으로 누르면 200 · SCHEDULE200_7이고 구독 주소 3종을 내려준다")
    void 로그인_없이_200_SCHEDULE200_7() throws Exception {
        // given
        given(calendarSubscriptionService.currentForParent("mother-token")).willReturn(
                new CalendarSubscriptionResponse("https://api.sudam.app/cal/ptok.ics",
                        "webcal://api.sudam.app/cal/ptok.ics",
                        "https://calendar.google.com/calendar/r?cid=webcal%3A%2F%2Fapi.sudam.app%2Fcal%2Fptok.ics",
                        LocalDateTime.of(2026, 12, 14, 15, 0)));

        // when & then
        mockMvc.perform(post("/api/v1/links/mother-token/calendar-subscription"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.isSuccess").value(true))
                .andExpect(jsonPath("$.code").value("SCHEDULE200_7"))
                .andExpect(jsonPath("$.result.feedUrl").value("https://api.sudam.app/cal/ptok.ics"))
                .andExpect(jsonPath("$.result.webcalUrl").value("webcal://api.sudam.app/cal/ptok.ics"))
                .andExpect(jsonPath("$.result.googleUrl").exists())
                .andExpect(jsonPath("$.result.issuedAt").value("2026-12-14T15:00:00"));
    }

    @Test
    @DisplayName("링크가 올바르지 않으면 404 · PARTICIPANT404_1이다")
    void 링크_오류는_404() throws Exception {
        // given
        given(calendarSubscriptionService.currentForParent("expired-token"))
                .willThrow(new ParticipantException(ParticipantErrorCode.LINK_NOT_FOUND));

        // when & then
        mockMvc.perform(post("/api/v1/links/expired-token/calendar-subscription"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("PARTICIPANT404_1"));
    }

    /**
     * 테스트용 보안 설정. 운영과 같이 /api/v1/links/**만 열고 나머지는 인증을 요구한다.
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
