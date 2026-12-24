package com.sudam.domain.tutoring.controller;

import com.sudam.domain.participant.exception.ParticipantException;
import com.sudam.domain.participant.exception.code.ParticipantErrorCode;
import com.sudam.domain.schedule.enums.EventCategory;
import com.sudam.domain.tutoring.dto.response.GuardianConsentResponse;
import com.sudam.domain.tutoring.dto.response.ParentTutoringResponse;
import com.sudam.domain.tutoring.enums.PaymentTiming;
import com.sudam.domain.tutoring.enums.TutoringStatus;
import com.sudam.domain.tutoring.enums.UpcomingType;
import com.sudam.domain.tutoring.service.ParentTutoringService;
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
import java.time.LocalTime;
import java.util.List;

import static org.hamcrest.Matchers.nullValue;
import static org.mockito.BDDMockito.given;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(ParentTutoringController.class)
@Import(ParentTutoringControllerTest.TestSecurityConfig.class)
@DisplayName("ParentTutoringController 학부모 수업 계획서 응답 형식")
class ParentTutoringControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private ParentTutoringService parentTutoringService;

    @Test
    @DisplayName("로그인 없이 토큰으로 열면 200 · TUTORING200_4이고 과외 안내 · 다가오는 수업을 내려준다")
    void 로그인_없이_열면_200_TUTORING200_4() throws Exception {
        // given
        given(parentTutoringService.get("mother-token")).willReturn(response());

        // when & then
        mockMvc.perform(get("/api/v1/links/mother-token"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.isSuccess").value(true))
                .andExpect(jsonPath("$.code").value("TUTORING200_4"))
                .andExpect(jsonPath("$.result.tutoringStatus").value("ACTIVE"))
                .andExpect(jsonPath("$.result.header.teacherName").value("한서윤"))
                .andExpect(jsonPath("$.result.plan").value(nullValue()))
                .andExpect(jsonPath("$.result.info.schedules[0].startTime").value("18:00"))
                .andExpect(jsonPath("$.result.info.settlementSessionCount").value(8))
                .andExpect(jsonPath("$.result.info.paymentTiming").value("PREPAID"))
                .andExpect(jsonPath("$.result.upcoming[0].type").value("FIRST_LESSON"))
                .andExpect(jsonPath("$.result.upcoming[0].date").value("2026-12-15"))
                .andExpect(jsonPath("$.result.upcoming[0].category").value(nullValue()))
                .andExpect(jsonPath("$.result.upcoming[1].type").value("SHARED_EVENT"))
                .andExpect(jsonPath("$.result.upcoming[1].date").value("2026-12-21"))
                .andExpect(jsonPath("$.result.upcoming[1].startTime").value(nullValue()))
                .andExpect(jsonPath("$.result.upcoming[1].category").value("EXAM"))
                .andExpect(jsonPath("$.result.homeworkConsent.visible").value(true));
    }

    @Test
    @DisplayName("응답에 교육비 금액 · 계좌 필드가 없다")
    void 금액_계좌_필드가_없다() throws Exception {
        // given
        given(parentTutoringService.get("mother-token")).willReturn(response());

        // when & then
        mockMvc.perform(get("/api/v1/links/mother-token"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result.info.tuitionFee").doesNotExist())
                .andExpect(jsonPath("$..accountNumber").isEmpty())
                .andExpect(jsonPath("$..phone").isEmpty())
                .andExpect(jsonPath("$..memo").isEmpty());
    }

    @Test
    @DisplayName("링크가 올바르지 않으면 404 · PARTICIPANT404_1 실패 응답이다")
    void 링크_오류는_404_PARTICIPANT404_1() throws Exception {
        // given
        given(parentTutoringService.get("expired-token"))
                .willThrow(new ParticipantException(ParticipantErrorCode.LINK_NOT_FOUND));

        // when & then
        mockMvc.perform(get("/api/v1/links/expired-token"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.isSuccess").value(false))
                .andExpect(jsonPath("$.code").value("PARTICIPANT404_1"));
    }

    @Test
    @DisplayName("로그인 없이 동의를 철회하면 200 · TUTORING200_12이고 agreed=false, agreedAt=null이다")
    void 동의_철회는_200_TUTORING200_12() throws Exception {
        // given
        given(parentTutoringService.withdrawGuardianConsent("mother-token"))
                .willReturn(new GuardianConsentResponse(false, null));

        // when & then
        mockMvc.perform(delete("/api/v1/links/mother-token/guardian-consent"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.isSuccess").value(true))
                .andExpect(jsonPath("$.code").value("TUTORING200_12"))
                .andExpect(jsonPath("$.result.agreed").value(false))
                .andExpect(jsonPath("$.result.agreedAt").value(nullValue()));
    }

    private ParentTutoringResponse response() {
        return new ParentTutoringResponse(TutoringStatus.ACTIVE,
                new ParentTutoringResponse.Header("한서윤", "영어", "윤서아"),
                null,
                new ParentTutoringResponse.Info(
                        List.of(new ParentTutoringResponse.Schedule(1, LocalTime.of(18, 0), LocalTime.of(20, 0))),
                        List.of(new ParentTutoringResponse.TextbookItem("수능특강")), 8, PaymentTiming.PREPAID),
                List.of(new ParentTutoringResponse.Upcoming(UpcomingType.FIRST_LESSON, LocalDate.of(2026, 12, 15),
                        LocalTime.of(18, 0)),
                        ParentTutoringResponse.Upcoming.sharedEvent(LocalDate.of(2026, 12, 21), EventCategory.EXAM)),
                new ParentTutoringResponse.HomeworkConsent(true, false));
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
