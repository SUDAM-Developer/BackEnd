package com.sudam.domain.tutoring.controller;

import com.sudam.domain.payment.dto.response.PaymentRequestResponse;
import com.sudam.domain.payment.enums.PaymentProduct;
import com.sudam.domain.payment.enums.PaymentRequestStatus;
import com.sudam.domain.tutoring.dto.response.TutoringDraftSaveResponse;
import com.sudam.domain.tutoring.exception.TutoringException;
import com.sudam.domain.tutoring.exception.code.TutoringErrorCode;
import com.sudam.domain.tutoring.service.TutoringDraftService;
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

import java.time.LocalDateTime;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.never;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(TutoringDraftController.class)
@Import(TutoringDraftControllerTest.TestSecurityConfig.class)
@DisplayName("TutoringDraftController 요청 바인딩 · 응답 형식")
class TutoringDraftControllerTest {

    private static final Long TEACHER_ID = 1L;
    private static final String URL = "/api/v1/tutoring-drafts";
    private static final String BODY = """
            {
              "preset": { "skipped": false, "parentUpdateAnswer": "EVERY_SESSION" },
              "student": { "name": "박도윤", "gradeLevel": 8, "subjects": ["MATH"] },
              "textbooks": [ { "name": "쎈 중2-1", "progressUnit": "SECTION", "startPosition": 1 } ],
              "schedules": [ { "dayOfWeek": 2, "startTime": "17:00", "endTime": "18:30" } ],
              "policy": { "settlementSessionCount": 8, "paymentTiming": "PREPAID", "tuitionFee": 360000 },
              "account": { "bankName": "국민은행", "accountNumber": "123456-01-401492", "accountHolder": "한서윤" },
              "settings": { "parentUpdateFrequency": "EVERY_SESSION", "homeworkNotifyEnabled": true },
              "invite": { "parents": [ { "phone": "010-2468-0525", "label": "MOTHER" } ] }
            }
            """;

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean private TutoringDraftService tutoringDraftService;

    @Test
    @DisplayName("임시 저장은 201 · TUTORING201_2이고 저장본 ID와 구독 결제 요청을 준다")
    void 임시_저장() throws Exception {
        // given
        given(tutoringDraftService.save(eq(TEACHER_ID), any())).willReturn(new TutoringDraftSaveResponse(7L, "박도윤",
                new PaymentRequestResponse(60L, PaymentProduct.SUBSCRIPTION, "구독", 4900, "한서윤",
                        PaymentRequestStatus.PENDING, LocalDateTime.of(2026, 12, 14, 14, 10), null, null)));

        // when & then
        mockMvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON).content(BODY).with(teacher()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.code").value("TUTORING201_2"))
                .andExpect(jsonPath("$.result.draftId").value(7))
                .andExpect(jsonPath("$.result.paymentRequest.product").value("SUBSCRIPTION"))
                .andExpect(jsonPath("$.result.paymentRequest.status").value("PENDING"));
    }

    @Test
    @DisplayName("구독 입금 확인 중이면 402 · TUTORING402_2다")
    void 승인_대기() throws Exception {
        // given
        given(tutoringDraftService.save(eq(TEACHER_ID), any()))
                .willThrow(new TutoringException(TutoringErrorCode.SUBSCRIPTION_PENDING));

        // when & then
        mockMvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON).content(BODY).with(teacher()))
                .andExpect(status().isPaymentRequired())
                .andExpect(jsonPath("$.isSuccess").value(false))
                .andExpect(jsonPath("$.code").value("TUTORING402_2"));
    }

    @Test
    @DisplayName("본문 검증은 과외 만들기와 같다: 학생 이름이 없으면 400 · COMMON400")
    void 본문_검증() throws Exception {
        // given
        String body = BODY.replace("\"name\": \"박도윤\", ", "");

        // when & then
        mockMvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON).content(body).with(teacher()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COMMON400"))
                .andExpect(jsonPath("$.result['student.name']").exists());
        then(tutoringDraftService).should(never()).save(anyLong(), any());
    }

    @Test
    @DisplayName("저장본이 없으면 200 · TUTORING200_6이고 result는 null이다")
    void 저장본_없음() throws Exception {
        // given
        given(tutoringDraftService.current(TEACHER_ID)).willReturn(null);

        // when & then
        mockMvc.perform(get(URL + "/current").with(teacher()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("TUTORING200_6"))
                .andExpect(jsonPath("$.result").doesNotExist());
    }

    @Test
    @DisplayName("저장본을 지우면 200 · TUTORING200_11이고 result가 없다")
    void 저장본_삭제() throws Exception {
        // when & then
        mockMvc.perform(delete(URL + "/7").with(teacher()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.isSuccess").value(true))
                .andExpect(jsonPath("$.code").value("TUTORING200_11"))
                .andExpect(jsonPath("$.message").value("저장해 둔 과외를 지웠습니다."))
                .andExpect(jsonPath("$.result").doesNotExist());
        then(tutoringDraftService).should().delete(TEACHER_ID, 7L);
    }

    @Test
    @DisplayName("없거나 남의 · 사용한 저장본이면 404 · TUTORING404_3이다")
    void 저장본_삭제_없음() throws Exception {
        // given
        willThrow(new TutoringException(TutoringErrorCode.DRAFT_NOT_FOUND))
                .given(tutoringDraftService).delete(TEACHER_ID, 7L);

        // when & then
        mockMvc.perform(delete(URL + "/7").with(teacher()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.isSuccess").value(false))
                .andExpect(jsonPath("$.code").value("TUTORING404_3"));
    }

    @Test
    @DisplayName("draftId가 숫자가 아니면 400 · COMMON400이고 서비스를 부르지 않는다")
    void 저장본_삭제_잘못된_ID() throws Exception {
        // when & then
        mockMvc.perform(delete(URL + "/abc").with(teacher()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COMMON400"));
        then(tutoringDraftService).should(never()).delete(anyLong(), anyLong());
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
