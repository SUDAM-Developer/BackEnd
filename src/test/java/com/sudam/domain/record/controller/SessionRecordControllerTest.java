package com.sudam.domain.record.controller;

import com.sudam.domain.record.dto.request.UpdateRecordRequest;
import com.sudam.domain.record.dto.response.UpdateRecordResponse;
import com.sudam.domain.record.service.TutoringRecordService;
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
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.never;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(SessionRecordController.class)
@Import(SessionRecordControllerTest.TestSecurityConfig.class)
@DisplayName("SessionRecordController 요청 바인딩 · 응답 형식")
class SessionRecordControllerTest {

    private static final Long TEACHER_ID = 1L;

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean private TutoringRecordService tutoringRecordService;

    @Test
    @DisplayName("기록 수정은 200 · RECORD200_2이고 회차 ID와 재계산 · 정정 여부를 돌려준다")
    void 기록_수정() throws Exception {
        // given
        given(tutoringRecordService.update(eq(TEACHER_ID), eq(1201L), any(UpdateRecordRequest.class)))
                .willReturn(new UpdateRecordResponse(1201L, false, false));

        // when & then
        mockMvc.perform(put("/api/v1/sessions/1201/record").with(teacher())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"progress": [{"textbookId": 11, "startPosition": 8, "endPosition": 9}],
                                 "understanding": "LOW", "previousHomeworkResult": "PARTIAL",
                                 "nextHomework": "9강 복습", "observationMemo": "집중이 흐트러짐"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.isSuccess").value(true))
                .andExpect(jsonPath("$.code").value("RECORD200_2"))
                .andExpect(jsonPath("$.result.sessionId").value(1201))
                .andExpect(jsonPath("$.result.reportRecalculated").value(false))
                .andExpect(jsonPath("$.result.revisionSaved").value(false));
    }

    @Test
    @DisplayName("이해도 · 진도가 없으면 400 · COMMON400이고 result에 필드별 메시지를 담는다")
    void 기록_수정_검증_실패() throws Exception {
        // when & then
        mockMvc.perform(put("/api/v1/sessions/1201/record").with(teacher())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"progress\": []}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.isSuccess").value(false))
                .andExpect(jsonPath("$.code").value("COMMON400"))
                .andExpect(jsonPath("$.result.understanding").value("이해도를 선택해 주세요."))
                .andExpect(jsonPath("$.result.progress").value("교재 진도를 하나 이상 입력해 주세요."));
        then(tutoringRecordService).should(never()).update(any(), any(), any());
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
