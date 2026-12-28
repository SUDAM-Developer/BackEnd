package com.sudam.domain.consult.controller;

import com.sudam.domain.consult.dto.request.ConsultStudentRequest;
import com.sudam.domain.consult.dto.response.ConsultMemoExtractionResponse;
import com.sudam.domain.consult.dto.response.ConsultStudentResponse;
import com.sudam.domain.consult.dto.response.ConsultStudentSaveResponse;
import com.sudam.domain.consult.enums.ConsultGoal;
import com.sudam.domain.consult.exception.ConsultException;
import com.sudam.domain.consult.exception.code.ConsultErrorCode;
import com.sudam.domain.consult.service.ConsultStudentService;
import com.sudam.domain.consult.service.memo.ConsultMemoExtractionService;
import com.sudam.domain.intro.dto.request.IntroChoiceRequest;
import com.sudam.domain.user.enums.Role;
import com.sudam.domain.user.enums.Subject;
import com.sudam.global.idempotency.InMemoryIdempotencyStore;
import com.sudam.global.security.oauth2.CustomOAuth2User;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(ConsultStudentController.class)
@Import(ConsultStudentControllerTest.TestSecurityConfig.class)
@DisplayName("ConsultStudentController 요청 검증 · 응답 형식")
class ConsultStudentControllerTest {

    private static final Long TEACHER_ID = 1L;
    private static final String URL = "/api/v1/consult-students";
    private static final String MEMO_URL = URL + "/memo-extractions";
    private static final String KEY = "22222222-2222-4222-8222-222222222222";
    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 14, 15, 0);
    private static final String GOALS = "\"goals\": [{ \"code\": \"SCHOOL_EXAM\" }, { \"code\": \"SUNEUNG\" }],";
    private static final String BODY = """
            {
              "studentName": "이도윤", "gradeLevel": 10, "gradeOther": null,
              "subject": "ENGLISH", "subjectOther": null,
              "currentLevel": { "code": "MIDDLE" },
              "goals": [{ "code": "SCHOOL_EXAM" }, { "code": "SUNEUNG" }],
              "upcomingExam": "12월 기말고사",
              "period": { "code": "OTHER", "other": "2개월" },
              "frequency": { "code": "W2" },
              "consultMemo": "실수가 많아요."
            }
            """;

    @Autowired private MockMvc mockMvc;
    @Autowired private InMemoryIdempotencyStore idempotencyStore;
    @MockitoBean private ConsultStudentService consultStudentService;
    @MockitoBean private ConsultMemoExtractionService consultMemoExtractionService;

    @BeforeEach
    void clearStore() {
        idempotencyStore.clear();
    }

    @Test
    @DisplayName("저장은 201 · CONSULT201_1이고, 같은 멱등 키로 다시 보내면 한 번만 저장하고 첫 응답을 재현한다")
    void 저장_201_멱등() throws Exception {
        // given
        given(consultStudentService.create(eq(TEACHER_ID), any(ConsultStudentRequest.class)))
                .willReturn(new ConsultStudentSaveResponse(12L, null, false, NOW));

        // when & then
        mockMvc.perform(create(BODY))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.code").value("CONSULT201_1"))
                .andExpect(jsonPath("$.result.consultStudentId").value(12))
                .andExpect(jsonPath("$.result.curriculumId").isEmpty())
                .andExpect(jsonPath("$.result.readOnly").value(false));
        mockMvc.perform(create(BODY))
                .andExpect(status().isCreated())
                .andExpect(header().string("Idempotent-Replayed", "true"));
        then(consultStudentService).should(times(1)).create(eq(TEACHER_ID), any(ConsultStudentRequest.class));
    }

    @Test
    @DisplayName("멱등 키가 없으면 400 · IDEMPOTENCY400_1이다")
    void 멱등_키_없음() throws Exception {
        mockMvc.perform(post(URL).with(teacher()).contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("IDEMPOTENCY400_1"));
        then(consultStudentService).should(never()).create(anyLong(), any());
    }

    @Test
    @DisplayName("필수(목표) 누락 · 학년 범위 밖 · 과목 기타 빈칸 · 기간 기타 빈칸은 400이고 result에 필드가 담긴다")
    void 검증_400() throws Exception {
        String noGoal = BODY.replace(GOALS, "");
        String badGrade = BODY.replace("\"gradeLevel\": 10", "\"gradeLevel\": 5");
        String otherSubject = BODY.replace("\"subject\": \"ENGLISH\"", "\"subject\": \"OTHER\"");
        String blankPeriod = BODY.replace("\"other\": \"2개월\"", "\"other\": \" \"");
        String otherGrade = BODY.replace("\"gradeLevel\": 10", "\"gradeLevel\": 0");

        mockMvc.perform(create(noGoal)).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COMMON400"))
                .andExpect(jsonPath("$.result.goals").exists());
        mockMvc.perform(create(badGrade, "22222226-2222-4222-8222-222222222222")).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.result.gradeLevelValid").exists());
        mockMvc.perform(create(otherSubject, "22222223-2222-4222-8222-222222222222")).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.result.subjectOtherFilled").exists());
        mockMvc.perform(create(blankPeriod, "22222224-2222-4222-8222-222222222222")).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.result['period.otherFilled']").exists());
        mockMvc.perform(create(otherGrade, "22222225-2222-4222-8222-222222222222")).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.result.gradeOtherFilled").exists());
        then(consultStudentService).should(never()).create(anyLong(), any());
    }

    @Test
    @DisplayName("학생 이름의 이모지는 400이고 result.studentName에 메시지가 담긴다. 상담 메모의 이모지는 저장된다")
    void 이름_이모지_400_메모_이모지_201() throws Exception {
        // given
        given(consultStudentService.create(eq(TEACHER_ID), any(ConsultStudentRequest.class)))
                .willReturn(new ConsultStudentSaveResponse(12L, null, false, NOW));

        // when & then
        mockMvc.perform(create(BODY.replaceFirst("\"studentName\": \"[^\"]+\"", "\"studentName\": \"도윤😀\"")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COMMON400"))
                .andExpect(jsonPath("$.result.studentName").value("학생 이름에는 이모지를 쓸 수 없어요."));
        mockMvc.perform(create(BODY.replace("실수가 많아요.", "실수가 많아요 😀"), "22222227-2222-4222-8222-222222222222"))
                .andExpect(status().isCreated());
        then(consultStudentService).should(times(1)).create(eq(TEACHER_ID), any(ConsultStudentRequest.class));
    }

    @Test
    @DisplayName("조회는 200 · CONSULT200_2, 없으면 404 · CONSULT404_1이다")
    void 조회() throws Exception {
        // given
        given(consultStudentService.get(TEACHER_ID, 12L)).willReturn(new ConsultStudentResponse(12L, "이도윤", 10,
                null, "고1", Subject.ENGLISH, null, "영어",
                new ConsultStudentResponse.Choice("MIDDLE", null, "중위권"),
                List.of(new ConsultStudentResponse.Choice("SCHOOL_EXAM", null, "내신 대비"),
                        new ConsultStudentResponse.Choice("SUNEUNG", null, "수능 대비")),
                new ConsultStudentResponse.Choice("SCHOOL_EXAM", null, "내신 대비"), "12월 기말고사",
                new ConsultStudentResponse.Choice("OTHER", "2개월", "2개월"),
                new ConsultStudentResponse.Choice("W2", null, "주 2회"), 8, 2, "실수가 많아요.", null, null, 10L, false,
                NOW, NOW));
        given(consultStudentService.get(TEACHER_ID, 99L))
                .willThrow(new ConsultException(ConsultErrorCode.CONSULT_STUDENT_NOT_FOUND));

        // when & then
        mockMvc.perform(get(URL + "/12").with(teacher()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("CONSULT200_2"))
                .andExpect(jsonPath("$.result.gradeLabel").value("고1"))
                .andExpect(jsonPath("$.result.subject").value("ENGLISH"))
                .andExpect(jsonPath("$.result.goals[1].label").value("수능 대비"))
                .andExpect(jsonPath("$.result.goal.code").value("SCHOOL_EXAM"))
                .andExpect(jsonPath("$.result.period.code").value("OTHER"))
                .andExpect(jsonPath("$.result.period.other").value("2개월"))
                .andExpect(jsonPath("$.result.periodWeeks").value(8))
                .andExpect(jsonPath("$.result.targetTutoringId").value(10))
                .andExpect(jsonPath("$.result.createdAt").value("2026-12-14T15:00:00"));
        mockMvc.perform(get(URL + "/99").with(teacher()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("CONSULT404_1"));
    }

    @Test
    @DisplayName("수정은 멱등 키 없이 200 · CONSULT200_3, 과외로 만든 뒤면 409 · CONSULT409_1이다")
    void 수정() throws Exception {
        // given
        given(consultStudentService.update(eq(TEACHER_ID), eq(12L), any(ConsultStudentRequest.class)))
                .willReturn(new ConsultStudentSaveResponse(12L, null, false, NOW));
        given(consultStudentService.update(eq(TEACHER_ID), eq(13L), any(ConsultStudentRequest.class)))
                .willThrow(new ConsultException(ConsultErrorCode.CONSULT_STUDENT_READ_ONLY));

        // when & then
        mockMvc.perform(patch(URL + "/12").with(teacher()).contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("CONSULT200_3"));
        mockMvc.perform(patch(URL + "/13").with(teacher()).contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CONSULT409_1"));
    }

    @Test
    @DisplayName("캡처 추출은 multipart 'image' 파트를 서비스에 넘기고 200 · CONSULT200_4로 글을 돌려준다")
    void 캡처_추출_200() throws Exception {
        // given
        MockMultipartFile image = new MockMultipartFile("image", "capture.png", MediaType.IMAGE_PNG_VALUE,
                new byte[]{(byte) 0x89, 0x50, 0x4E, 0x47});
        given(consultMemoExtractionService.extract(argThat(file -> file != null && file.getSize() == 4)))
                .willReturn(new ConsultMemoExtractionResponse("학부모: 실수가 많아요."));

        // when & then
        mockMvc.perform(multipart(MEMO_URL).file(image).with(teacher()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.isSuccess").value(true))
                .andExpect(jsonPath("$.code").value("CONSULT200_4"))
                .andExpect(jsonPath("$.result.text").value("학부모: 실수가 많아요."));
    }

    @Test
    @DisplayName("image 파트 없이 보내면 서비스가 null을 받아 400 · CONSULT400_1로 답한다")
    void 캡처_추출_파트_없음_400() throws Exception {
        // given
        given(consultMemoExtractionService.extract(isNull()))
                .willThrow(new ConsultException(ConsultErrorCode.CAPTURE_IMAGE_INVALID));

        // when & then
        mockMvc.perform(multipart(MEMO_URL).file(new MockMultipartFile("other", new byte[]{1})).with(teacher()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.isSuccess").value(false))
                .andExpect(jsonPath("$.code").value("CONSULT400_1"));
    }

    @Test
    @DisplayName("상담 내용을 못 찾으면 400 · CONSULT400_2다")
    void 캡처_추출_글자_없음_400() throws Exception {
        // given
        given(consultMemoExtractionService.extract(any(MultipartFile.class)))
                .willThrow(new ConsultException(ConsultErrorCode.CAPTURE_TEXT_NOT_FOUND));

        // when & then
        mockMvc.perform(multipart(MEMO_URL).file(new MockMultipartFile("image", new byte[]{1})).with(teacher()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("CONSULT400_2"));
    }

    @Test
    @DisplayName("목표는 고른 순서대로 여러 개 받고, 옛 단일 필드(goal)도 하나짜리 목록으로 받는다")
    void 목표_복수_옛_필드() throws Exception {
        // given
        given(consultStudentService.create(eq(TEACHER_ID), any(ConsultStudentRequest.class)))
                .willReturn(new ConsultStudentSaveResponse(12L, null, false, NOW));

        // when
        mockMvc.perform(create(BODY)).andExpect(status().isCreated());
        mockMvc.perform(create(BODY.replace(GOALS, "\"goal\": { \"code\": \"OTHER\", \"other\": \"논술\" },"),
                "22222228-2222-4222-8222-222222222222")).andExpect(status().isCreated());

        // then
        ArgumentCaptor<ConsultStudentRequest> requests = ArgumentCaptor.forClass(ConsultStudentRequest.class);
        then(consultStudentService).should(times(2)).create(eq(TEACHER_ID), requests.capture());
        assertThat(requests.getAllValues().get(0).goals()).extracting(IntroChoiceRequest::code)
                .containsExactly(ConsultGoal.SCHOOL_EXAM, ConsultGoal.SUNEUNG);
        assertThat(requests.getAllValues().get(1).goals())
                .containsExactly(new IntroChoiceRequest<>(ConsultGoal.OTHER, "논술"));
    }

    @Test
    @DisplayName("목표가 빈 목록이거나 같은 목표가 두 번이면 400이고 result에 필드가 담긴다")
    void 목표_검증() throws Exception {
        mockMvc.perform(create(BODY.replace(GOALS, "\"goals\": [],"))).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.result.goals").exists());
        mockMvc.perform(create(BODY.replace(GOALS, "\"goals\": [{ \"code\": \"BASICS\" }, { \"code\": \"BASICS\" }],"),
                        "22222229-2222-4222-8222-222222222222")).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.result.goalsDistinct").exists());
        then(consultStudentService).should(never()).create(anyLong(), any());
    }

    @Test
    @DisplayName("multipart가 아니면 415 · COMMON415이고 서비스를 부르지 않는다")
    void 캡처_추출_multipart_아님_415() throws Exception {
        mockMvc.perform(post(MEMO_URL).with(teacher()).contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isUnsupportedMediaType())
                .andExpect(jsonPath("$.code").value("COMMON415"));
        then(consultMemoExtractionService).should(never()).extract(any());
    }

    private static MockHttpServletRequestBuilder create(String json) {
        return create(json, KEY);
    }

    private static MockHttpServletRequestBuilder create(String json, String key) {
        return post(URL).with(teacher()).header("Idempotency-Key", key)
                .contentType(MediaType.APPLICATION_JSON).content(json);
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

        // 멱등 인터셉터가 WebMvcConfig에 등록돼 있어 슬라이스에도 저장소 빈이 필요하다.
        @Bean
        InMemoryIdempotencyStore idempotencyStore() {
            return new InMemoryIdempotencyStore();
        }
    }
}
