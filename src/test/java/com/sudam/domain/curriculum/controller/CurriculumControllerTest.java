package com.sudam.domain.curriculum.controller;

import com.sudam.domain.curriculum.service.CurriculumTutoringLinkService;
import com.sudam.domain.user.enums.Subject;
import com.sudam.domain.tutoring.dto.request.TutoringCreateRequest;
import com.sudam.domain.curriculum.dto.response.CurriculumHandoffResponse;
import com.sudam.domain.curriculum.dto.CurriculumSuggestion;
import com.sudam.domain.curriculum.dto.LessonPart;
import com.sudam.domain.curriculum.dto.request.CurriculumEditRequest;
import com.sudam.domain.curriculum.dto.response.CurriculumResponse;
import com.sudam.domain.curriculum.enums.CurriculumAiStatus;
import com.sudam.domain.curriculum.enums.CurriculumTextbookRole;
import com.sudam.domain.curriculum.exception.CurriculumException;
import com.sudam.domain.curriculum.exception.code.CurriculumErrorCode;
import com.sudam.domain.curriculum.service.CurriculumGenerationService;
import com.sudam.domain.curriculum.service.CurriculumHandoffService;
import com.sudam.domain.curriculum.service.CurriculumService;
import com.sudam.domain.tutoring.enums.PaymentTiming;
import com.sudam.domain.tutoring.enums.ProgressUnit;
import com.sudam.domain.user.enums.Role;
import com.sudam.global.ai.exception.AiException;
import com.sudam.global.ai.exception.code.AiErrorCode;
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

import java.time.LocalTime;
import java.time.LocalDateTime;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.never;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(CurriculumController.class)
@Import(CurriculumControllerTest.TestSecurityConfig.class)
@DisplayName("CurriculumController 응답 형식")
class CurriculumControllerTest {

    private static final Long TEACHER_ID = 1L;

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean private CurriculumGenerationService curriculumGenerationService;
    @MockitoBean private CurriculumService curriculumService;
    @MockitoBean private CurriculumHandoffService curriculumHandoffService;
    @MockitoBean private CurriculumTutoringLinkService curriculumTutoringLinkService;

    private static CurriculumResponse response() {
        return new CurriculumResponse(30L, 12L, null, 10L, "박도윤", "중2", "수학", "중위권 → 12월 기말고사 내신 대비", "3개월",
                "주 2회", 12, 2, 90, 24, CurriculumAiStatus.DONE, true, false, ProgressUnit.SECTION,
                List.of(new CurriculumResponse.Textbook(11L, "개념원리 중2", CurriculumTextbookRole.MAIN_CANDIDATE, true)),
                List.of(new CurriculumResponse.Stage(1, "1~2주", 2, "진단과 개념", "진단 테스트로 약한 단원 찾기", null)),
                List.of(new LessonPart("숙제 확인", 10)),
                new CurriculumSuggestion(List.of("수", "토"), "18:00", "19:30", 8, PaymentTiming.PREPAID, 360000),
                List.of("12월 기말고사까지 남은 기간에 맞춰 진도를 거꾸로 짰어요"),
                LocalDateTime.of(2026, 12, 16, 15, 0), null);
    }

    @Test
    @DisplayName("초안 받기는 200 · CURRICULUM200_1이고 화면 값을 내려준다")
    void 초안_받기() throws Exception {
        // given
        given(curriculumGenerationService.generate(TEACHER_ID, 12L)).willReturn(response());

        // when & then
        mockMvc.perform(post("/api/v1/consult-students/12/curriculum").with(teacher()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("CURRICULUM200_1"))
                .andExpect(jsonPath("$.result.goalLine").value("중위권 → 12월 기말고사 내신 대비"))
                .andExpect(jsonPath("$.result.totalLessons").value(24))
                .andExpect(jsonPath("$.result.textbooks[0].isSelected").value(true))
                .andExpect(jsonPath("$.result.stages[0].periodLabel").value("1~2주"))
                .andExpect(jsonPath("$.result.suggestion.days[1]").value("토"))
                .andExpect(jsonPath("$.result.suggestion.paymentTiming").value("PREPAID"))
                .andExpect(jsonPath("$.result.isAiDraft").value(true))
                .andExpect(jsonPath("$.result.readOnly").value(false));
    }

    @Test
    @DisplayName("이용권 없음 402 · CURRICULUM402_1, 입금 확인 중 402_2, AI 실패 503 · AI503_1")
    void 초안_받기_실패() throws Exception {
        // given
        given(curriculumGenerationService.generate(TEACHER_ID, 12L))
                .willThrow(new CurriculumException(CurriculumErrorCode.PASS_REQUIRED))
                .willThrow(new CurriculumException(CurriculumErrorCode.PASS_PAYMENT_PENDING))
                .willThrow(new AiException(AiErrorCode.AI_CALL_FAILED));

        // when & then
        mockMvc.perform(post("/api/v1/consult-students/12/curriculum").with(teacher()))
                .andExpect(status().isPaymentRequired())
                .andExpect(jsonPath("$.code").value("CURRICULUM402_1"));
        mockMvc.perform(post("/api/v1/consult-students/12/curriculum").with(teacher()))
                .andExpect(status().isPaymentRequired())
                .andExpect(jsonPath("$.code").value("CURRICULUM402_2"));
        mockMvc.perform(post("/api/v1/consult-students/12/curriculum").with(teacher()))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.code").value("AI503_1"));
    }

    @Test
    @DisplayName("보기는 200 · CURRICULUM200_2, 고치기는 200 · CURRICULUM200_3")
    void 보기_고치기() throws Exception {
        // given
        given(curriculumService.get(TEACHER_ID, 30L)).willReturn(response());
        given(curriculumService.edit(eq(TEACHER_ID), eq(30L), any(CurriculumEditRequest.class)))
                .willReturn(response());

        // when & then
        mockMvc.perform(get("/api/v1/curricula/30").with(teacher()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("CURRICULUM200_2"));
        mockMvc.perform(patch("/api/v1/curricula/30").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"mainTextbookId\":11,\"stages\":[{\"sortOrder\":1,\"content\":\"진단 두 번\"}]}")
                        .with(teacher()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("CURRICULUM200_3"));
    }

    @Test
    @DisplayName("단계 내용 200자 초과 · 순서 없음은 400이고 서비스를 부르지 않는다")
    void 고치기_검증() throws Exception {
        // when & then
        mockMvc.perform(patch("/api/v1/curricula/30").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"stages\":[{\"sortOrder\":1,\"content\":\"" + "가".repeat(201) + "\"}]}")
                        .with(teacher()))
                .andExpect(status().isBadRequest());
        mockMvc.perform(patch("/api/v1/curricula/30").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"stages\":[{\"content\":\"a\"}]}")
                        .with(teacher()))
                .andExpect(status().isBadRequest());
        then(curriculumService).should(never()).edit(any(), any(), any());
    }

    @Test
    @DisplayName("이 커리큘럼으로 과외 만들기는 200 · CURRICULUM200_4이고 과외 만들기 요청 모양으로 내려준다, 이미 과외로 만들었으면 409_3")
    void 넘기기() throws Exception {
        // given
        given(curriculumHandoffService.handOff(TEACHER_ID, 30L))
                .willReturn(new CurriculumHandoffResponse(30L, 12L,
                        new TutoringCreateRequest.Student("박도윤", 8, null, List.of(Subject.MATH), null),
                        List.of(new TutoringCreateRequest.TextbookItem("개념원리 중2", ProgressUnit.SECTION, null, 1)),
                        List.of(new TutoringCreateRequest.ScheduleItem(3, LocalTime.of(18, 0), LocalTime.of(19, 30))),
                        new TutoringCreateRequest.Policy(8, PaymentTiming.PREPAID, 360000), null))
                .willThrow(new CurriculumException(CurriculumErrorCode.ALREADY_HANDED_OFF));

        // when & then
        mockMvc.perform(post("/api/v1/curricula/30/handoff").with(teacher()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("CURRICULUM200_4"))
                .andExpect(jsonPath("$.result.student.subjects[0]").value("MATH"))
                .andExpect(jsonPath("$.result.textbooks[0].startPosition").value(1))
                .andExpect(jsonPath("$.result.schedules[0].dayOfWeek").value(3))
                .andExpect(jsonPath("$.result.schedules[0].startTime").value("18:00:00"))
                .andExpect(jsonPath("$.result.policy.settlementSessionCount").value(8))
                .andExpect(jsonPath("$.result.account").isEmpty());
        mockMvc.perform(post("/api/v1/curricula/30/handoff").with(teacher()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CURRICULUM409_3"));
    }

    @Test
    @DisplayName("기존 과외에 연결은 200 · CURRICULUM200_5, 이미 다른 커리큘럼이 연결됐으면 409 · CURRICULUM409_4")
    void 기존_과외에_연결() throws Exception {
        // given
        given(curriculumTutoringLinkService.link(TEACHER_ID, 30L))
                .willReturn(response())
                .willThrow(new CurriculumException(CurriculumErrorCode.TUTORING_HAS_CURRICULUM));

        // when & then
        mockMvc.perform(post("/api/v1/curricula/30/tutoring-link").with(teacher()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("CURRICULUM200_5"))
                .andExpect(jsonPath("$.result.targetTutoringId").value(10));
        mockMvc.perform(post("/api/v1/curricula/30/tutoring-link").with(teacher()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CURRICULUM409_4"));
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
