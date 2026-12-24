package com.sudam.domain.intro.controller;

import com.sudam.domain.intro.dto.response.IntroResponse;
import com.sudam.domain.intro.enums.IntroFillStatus;
import com.sudam.domain.intro.enums.IntroLengthMode;
import com.sudam.domain.intro.enums.IntroSectionKey;
import com.sudam.domain.intro.exception.IntroException;
import com.sudam.domain.intro.exception.code.IntroErrorCode;
import com.sudam.domain.intro.service.IntroGenerationService;
import com.sudam.domain.intro.service.IntroService;
import com.sudam.domain.payment.enums.IntroState;
import com.sudam.domain.user.enums.Role;
import com.sudam.domain.user.enums.Subject;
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

import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.never;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(IntroController.class)
@Import(IntroControllerTest.TestSecurityConfig.class)
@DisplayName("IntroController 요청 바인딩 · 검증 · 응답 형식")
class IntroControllerTest {

    private static final Long TEACHER_ID = 1L;
    private static final String URL = "/api/v1/intros/me";
    private static final String BODY = """
            {
              "schoolMajor": "이화여대 영어교육과",
              "currentStatus": { "code": "ENROLLED" },
              "targetLevel": { "code": "HIGH" },
              "fitStudent": { "code": "TOP_KEEP" },
              "experience": { "code": "OTHER", "other": "교회 학생부 교사" },
              "strengths": [ { "code": "EXAM_ANALYSIS" }, { "code": "OTHER", "other": "영어 회화" } ],
              "style": { "code": "SCHOOL_EXAM" },
              "achievementLine": "3등급이던 모의고사를 6개월 만에 1등급으로 올렸어요"
            }
            """;

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean private IntroService introService;
    @MockitoBean private IntroGenerationService introGenerationService;

    private static IntroResponse response() {
        return new IntroResponse(IntroState.DIAGNOSED, null, new IntroResponse.TypicalLength(900, 2300),
                List.of(Subject.ENGLISH), null, null, null, null, IntroLengthMode.NORMAL, null, 120,
                List.of(new IntroResponse.Section(IntroSectionKey.HEADLINE, 1, "한 줄 소개", true, 49,
                                IntroFillStatus.FILLED, true, true, null, 40),
                        new IntroResponse.Section(IntroSectionKey.CARE, 6, "관리 방식", true, 70,
                                IntroFillStatus.SUDAM_FILLS, true, false, "숙제는 다음 수업 첫 10분에", 80)));
    }

    @Test
    @DisplayName("입력 저장은 200 · INTRO200_1이다")
    void 입력_저장() throws Exception {
        // given
        given(introService.saveInputs(eq(TEACHER_ID), any())).willReturn(response());

        // when & then
        mockMvc.perform(put(URL).contentType(MediaType.APPLICATION_JSON).content(BODY).with(teacher()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("INTRO200_1"))
                .andExpect(jsonPath("$.result.status").value("DIAGNOSED"));
    }

    @Test
    @DisplayName("필수 항목(가르칠 학생)이 없으면 400이고 result에 필드가 담긴다")
    void 필수_누락() throws Exception {
        // given
        String body = BODY.replace("\"targetLevel\": { \"code\": \"HIGH\" },", "");

        // when & then
        mockMvc.perform(put(URL).contentType(MediaType.APPLICATION_JSON).content(body).with(teacher()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COMMON400"))
                .andExpect(jsonPath("$.result.targetLevel").exists());
        then(introService).should(never()).saveInputs(anyLong(), any());
    }

    @Test
    @DisplayName("기타를 골랐는데 입력칸이 비면 400이다")
    void 기타_빈칸() throws Exception {
        // given
        String body = BODY.replace("\"other\": \"교회 학생부 교사\"", "\"other\": \"  \"");

        // when & then
        mockMvc.perform(put(URL).contentType(MediaType.APPLICATION_JSON).content(body).with(teacher()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.result['experience.otherFilled']").exists());
    }

    @Test
    @DisplayName("강점이 3개거나 같은 강점이 두 번이면 400이다")
    void 강점_개수_중복() throws Exception {
        // given
        String three = BODY.replace("{ \"code\": \"EXAM_ANALYSIS\" },",
                "{ \"code\": \"EXAM_ANALYSIS\" }, { \"code\": \"GRADES\" },");
        String duplicated = BODY.replace("{ \"code\": \"OTHER\", \"other\": \"영어 회화\" }",
                "{ \"code\": \"EXAM_ANALYSIS\" }");

        // when & then
        mockMvc.perform(put(URL).contentType(MediaType.APPLICATION_JSON).content(three).with(teacher()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.result.strengths").exists());
        mockMvc.perform(put(URL).contentType(MediaType.APPLICATION_JSON).content(duplicated).with(teacher()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.result.strengthsDistinct").exists());
    }

    @Test
    @DisplayName("학교 · 전공이 24자를 넘으면 400이다")
    void 학교_길이() throws Exception {
        // given
        String body = BODY.replace("이화여대 영어교육과", "가".repeat(25));

        // when & then
        mockMvc.perform(put(URL).contentType(MediaType.APPLICATION_JSON).content(body).with(teacher()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.result.schoolMajor").exists());
    }

    @Test
    @DisplayName("임시 저장은 빈 칸 · 내용 없는 기타가 있어도 200 · INTRO200_7이다")
    void 임시_저장() throws Exception {
        // given
        given(introService.saveDraft(eq(TEACHER_ID), any())).willReturn(response());
        String body = """
                { "schoolMajor": "이화여대", "currentStatus": { "code": "OTHER" }, "strengths": [ { "code": "OTHER", "other": "" } ] }
                """;

        // when & then
        mockMvc.perform(put(URL + "/draft").contentType(MediaType.APPLICATION_JSON).content(body).with(teacher()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("INTRO200_7"));
        mockMvc.perform(put(URL + "/draft").contentType(MediaType.APPLICATION_JSON).content("{}").with(teacher()))
                .andExpect(status().isOk());
    }

    @Test
    @DisplayName("임시 저장도 글자 수와 강점 2개 상한을 넘으면 400이고 result에 필드가 담긴다")
    void 임시_저장_상한() throws Exception {
        // given
        String body = """
                { "schoolMajor": "%s", "style": { "code": "OTHER", "other": "%s" }, "achievementLine": "%s",
                  "strengths": [ { "code": "GRADES" }, { "code": "DIAGNOSIS" }, { "code": "OTHER" } ] }
                """.formatted("가".repeat(25), "가".repeat(21), "가".repeat(81));

        // when & then
        mockMvc.perform(put(URL + "/draft").contentType(MediaType.APPLICATION_JSON).content(body).with(teacher()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COMMON400"))
                .andExpect(jsonPath("$.result.schoolMajor").exists())
                .andExpect(jsonPath("$.result['style.other']").exists())
                .andExpect(jsonPath("$.result.achievementLine").exists())
                .andExpect(jsonPath("$.result.strengths").exists());
        then(introService).should(never()).saveDraft(anyLong(), any());
    }

    @Test
    @DisplayName("조회는 INTRO200_2이고 잠긴 칸은 isLocked=true, body가 없다")
    void 조회() throws Exception {
        // given
        given(introService.get(TEACHER_ID)).willReturn(response());

        // when & then
        mockMvc.perform(get(URL).with(teacher()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("INTRO200_2"))
                .andExpect(jsonPath("$.result.typicalLength.max").value(2300))
                .andExpect(jsonPath("$.result.sections[0].isLocked").value(true))
                .andExpect(jsonPath("$.result.sections[0].isAiDraft").value(true))
                .andExpect(jsonPath("$.result.sections[0].body").doesNotExist())
                .andExpect(jsonPath("$.result.sections[1].body").value("숙제는 다음 수업 첫 10분에"));
    }

    @Test
    @DisplayName("칸 고치기는 INTRO200_3이고, 잠겨 있으면 403 · INTRO403_1이다")
    void 칸_고치기() throws Exception {
        // given
        given(introService.editSection(TEACHER_ID, IntroSectionKey.CARE, "고친 내용")).willReturn(response());
        given(introService.editSection(TEACHER_ID, IntroSectionKey.HEADLINE, "고친 내용"))
                .willThrow(new IntroException(IntroErrorCode.INTRO_LOCKED));

        // when & then
        mockMvc.perform(patch(URL + "/sections/CARE").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"body\":\"고친 내용\"}").with(teacher()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("INTRO200_3"));
        mockMvc.perform(patch(URL + "/sections/HEADLINE").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"body\":\"고친 내용\"}").with(teacher()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("INTRO403_1"));
    }

    @Test
    @DisplayName("없는 칸 키나 빈 본문은 400이다")
    void 칸_고치기_검증() throws Exception {
        // when & then
        mockMvc.perform(patch(URL + "/sections/UNKNOWN").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"body\":\"고친 내용\"}").with(teacher()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.result.sectionKey").exists());
        mockMvc.perform(patch(URL + "/sections/CARE").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"body\":\"   \"}").with(teacher()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.result.body").exists());
        then(introService).should(never()).editSection(anyLong(), any(), any());
    }

    @Test
    @DisplayName("길이는 INTRO200_4, 복사는 INTRO200_5다")
    void 길이_복사() throws Exception {
        // given
        given(introService.changeLength(TEACHER_ID, IntroLengthMode.SHORT)).willReturn(response());
        given(introService.markCopied(TEACHER_ID)).willReturn(response());

        // when & then
        mockMvc.perform(patch(URL + "/length").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"lengthMode\":\"SHORT\"}").with(teacher()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("INTRO200_4"));
        mockMvc.perform(post(URL + "/copies").with(teacher()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("INTRO200_5"));
    }

    @Test
    @DisplayName("AI 생성은 200 · INTRO200_6이고 GET과 같은 모양을 내려준다")
    void AI_생성() throws Exception {
        // given
        given(introGenerationService.generate(TEACHER_ID)).willReturn(response());

        // when & then
        mockMvc.perform(post(URL + "/generation").with(teacher()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("INTRO200_6"))
                .andExpect(jsonPath("$.result.sections[1].sectionKey").value("CARE"))
                .andExpect(jsonPath("$.result.sections[1].fillStatus").value("SUDAM_FILLS"));
    }

    @Test
    @DisplayName("AI 생성 실패는 503 · AI503_1, 생성 중은 409 · INTRO409_1")
    void AI_생성_실패() throws Exception {
        // given
        given(introGenerationService.generate(TEACHER_ID))
                .willThrow(new AiException(AiErrorCode.AI_CALL_FAILED))
                .willThrow(new IntroException(IntroErrorCode.INTRO_GENERATING));

        // when & then
        mockMvc.perform(post(URL + "/generation").with(teacher()))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.isSuccess").value(false))
                .andExpect(jsonPath("$.code").value("AI503_1"));
        mockMvc.perform(post(URL + "/generation").with(teacher()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("INTRO409_1"));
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
