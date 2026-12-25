package com.sudam.domain.record.controller;

import com.sudam.domain.record.dto.response.ParentLessonUpdateResponse;
import com.sudam.domain.record.dto.response.SessionHomeworkResponse;
import com.sudam.domain.record.enums.HomeworkResult;
import com.sudam.domain.record.enums.Understanding;
import com.sudam.domain.record.exception.RecordException;
import com.sudam.domain.record.exception.code.RecordErrorCode;
import com.sudam.domain.record.service.SessionRecordLinkService;
import com.sudam.domain.tutoring.enums.ProgressUnit;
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

import java.time.LocalDate;
import java.util.List;

import static org.hamcrest.Matchers.nullValue;
import static org.mockito.BDDMockito.given;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest({ParentSessionRecordController.class, StudentSessionRecordController.class})
@Import(SessionRecordLinkControllerTest.TestSecurityConfig.class)
@DisplayName("수업 근황 · 다음 숙제 링크 컨트롤러 응답 형식")
class SessionRecordLinkControllerTest {

    private static final LocalDate DATE = LocalDate.of(2026, 9, 30);

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private SessionRecordLinkService sessionRecordLinkService;

    @Test
    @DisplayName("로그인 없이 학부모 수업 근황을 열면 200 · RECORD200_3이고 수업 현황 · 진도 · 지난 근황을 내려준다")
    void 수업_근황_200() throws Exception {
        // given
        ParentLessonUpdateResponse.Progress progress =
                new ParentLessonUpdateResponse.Progress("수능특강", ProgressUnit.CUSTOM, "강", 5);
        given(sessionRecordLinkService.getLessonUpdate("mother-token", 301L)).willReturn(
                ParentLessonUpdateResponse.builder()
                        .studentName("윤서아").teacherName("한서윤").date(DATE)
                        .cycle(new ParentLessonUpdateResponse.Cycle(7, 8))
                        .understanding(Understanding.HIGH).previousHomeworkResult(HomeworkResult.DONE)
                        .progress(List.of(progress)).nextHomework("7강 예습").observationMemo(null)
                        .recentUpdates(List.of(new ParentLessonUpdateResponse.RecentUpdate(DATE.minusDays(2),
                                List.of(new ParentLessonUpdateResponse.Progress("수능특강", ProgressUnit.CUSTOM, "강", 4)))))
                        .build());

        // when & then
        mockMvc.perform(get("/api/v1/links/mother-token/sessions/301/lesson-update"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.isSuccess").value(true))
                .andExpect(jsonPath("$.code").value("RECORD200_3"))
                .andExpect(jsonPath("$.result.date").value("2026-09-30"))
                .andExpect(jsonPath("$.result.cycle.noInCycle").value(7))
                .andExpect(jsonPath("$.result.cycle.settlementSessionCount").value(8))
                .andExpect(jsonPath("$.result.understanding").value("HIGH"))
                .andExpect(jsonPath("$.result.progress[0].customUnitLabel").value("강"))
                .andExpect(jsonPath("$.result.progress[0].endPosition").value(5))
                .andExpect(jsonPath("$.result.observationMemo").value(nullValue()))
                .andExpect(jsonPath("$.result.recentUpdates[0].date").value("2026-09-28"))
                .andExpect(jsonPath("$.result.recentUpdates[0].progress[0].endPosition").value(4));
    }

    @Test
    @DisplayName("학부모 · 학생 다음 숙제는 200 · RECORD200_4이고 이해도 없이 교재 · 다음 숙제를 내려준다")
    void 다음_숙제_200() throws Exception {
        // given
        SessionHomeworkResponse homework = new SessionHomeworkResponse("한서윤", DATE, List.of("수능특강 영어"), "7강 예습");
        given(sessionRecordLinkService.getHomework("mother-token", 301L)).willReturn(homework);
        given(sessionRecordLinkService.getHomeworkForStudent("student-token", 301L)).willReturn(homework);

        // when & then
        for (String path : List.of("/api/v1/links/mother-token/sessions/301/homework",
                "/api/v1/student-links/student-token/sessions/301/homework")) {
            mockMvc.perform(get(path))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.code").value("RECORD200_4"))
                    .andExpect(jsonPath("$.result.textbooks[0]").value("수능특강 영어"))
                    .andExpect(jsonPath("$.result.nextHomework").value("7강 예습"))
                    .andExpect(jsonPath("$.result.understanding").doesNotExist());
        }
    }

    @Test
    @DisplayName("그 과외의 기록한 회차가 아니면 404 · RECORD404_5 실패 응답이다")
    void 기록_없음_404() throws Exception {
        // given
        given(sessionRecordLinkService.getLessonUpdate("mother-token", 999L))
                .willThrow(new RecordException(RecordErrorCode.RECORD_NOT_FOUND));

        // when & then
        mockMvc.perform(get("/api/v1/links/mother-token/sessions/999/lesson-update"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.isSuccess").value(false))
                .andExpect(jsonPath("$.code").value("RECORD404_5"));
    }

    // 운영 SecurityConfig는 OAuth2 · JWT 빈을 요구해 슬라이스에서 띄울 수 없어, 운영과 같이 두 링크 경로만 연다.
    @TestConfiguration
    static class TestSecurityConfig {

        @Bean
        SecurityFilterChain testFilterChain(HttpSecurity http) throws Exception {
            return http
                    .csrf(AbstractHttpConfigurer::disable)
                    .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                    .authorizeHttpRequests(auth -> auth
                            .requestMatchers("/api/v1/links/**", "/api/v1/student-links/**").permitAll()
                            .anyRequest().authenticated())
                    .build();
        }
    }
}
