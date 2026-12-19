package com.sudam.domain.home.controller;

import com.sudam.domain.home.dto.response.HomeTodoResponse;
import com.sudam.domain.home.service.HomeTodoService;
import com.sudam.domain.share.enums.ShareKind;
import com.sudam.domain.user.enums.Role;
import com.sudam.global.security.oauth2.CustomOAuth2User;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import static org.mockito.BDDMockito.given;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(HomeController.class)
@Import(HomeControllerTest.TestSecurityConfig.class)
@DisplayName("HomeController 응답 형식")
class HomeControllerTest {

    private static final Long TEACHER_ID = 1L;

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private HomeTodoService homeTodoService;

    @Test
    @DisplayName("홈 할 일은 200 · HOME200_1이고 다섯 건수와 가장 오래된 안 보낸 카톡 · 보강 답변 확인 건을 내려준다")
    void 홈_할_일_조회() throws Exception {
        // given
        given(homeTodoService.findTodos(TEACHER_ID)).willReturn(HomeTodoResponse.builder()
                .unrecordedSessionCount(1)
                .unsentShareCount(2)
                .oldestUnsentShare(new HomeTodoResponse.UnsentShare(501L, ShareKind.LESSON_UPDATE, 88L, 12L))
                .reportToSendCount(0)
                .unpaidInvoiceCount(3)
                .makeupReplyCount(2)
                .oldestMakeupReply(new HomeTodoResponse.MakeupReply(900L, 10L))
                .build());

        // when & then
        mockMvc.perform(get("/api/v1/home/todos").with(teacher()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.isSuccess").value(true))
                .andExpect(jsonPath("$.code").value("HOME200_1"))
                .andExpect(jsonPath("$.result.unrecordedSessionCount").value(1))
                .andExpect(jsonPath("$.result.unsentShareCount").value(2))
                .andExpect(jsonPath("$.result.oldestUnsentShare.shareId").value(501))
                .andExpect(jsonPath("$.result.oldestUnsentShare.kind").value("LESSON_UPDATE"))
                .andExpect(jsonPath("$.result.oldestUnsentShare.sourceId").value(88))
                .andExpect(jsonPath("$.result.oldestUnsentShare.participantId").value(12))
                .andExpect(jsonPath("$.result.reportToSendCount").value(0))
                .andExpect(jsonPath("$.result.unpaidInvoiceCount").value(3))
                .andExpect(jsonPath("$.result.makeupReplyCount").value(2))
                .andExpect(jsonPath("$.result.oldestMakeupReply.makeupRequestId").value(900))
                .andExpect(jsonPath("$.result.oldestMakeupReply.tutoringId").value(10));
    }

    @Test
    @DisplayName("안 보낸 카톡이 없으면 oldestUnsentShare를 null로 내려준다")
    void 안_보낸_카톡_없음() throws Exception {
        // given
        given(homeTodoService.findTodos(TEACHER_ID)).willReturn(HomeTodoResponse.builder().build());

        // when & then
        mockMvc.perform(get("/api/v1/home/todos").with(teacher()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("HOME200_1"))
                .andExpect(jsonPath("$.result.unsentShareCount").value(0))
                .andExpect(jsonPath("$.result.oldestUnsentShare").isEmpty())
                .andExpect(jsonPath("$.result.makeupReplyCount").value(0))
                .andExpect(jsonPath("$.result.oldestMakeupReply").isEmpty());
    }

    private static RequestPostProcessor teacher() {
        CustomOAuth2User principal = new CustomOAuth2User(TEACHER_ID, Role.TEACHER);
        return authentication(new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities()));
    }

    /**
     * 테스트용 보안 설정. 운영 SecurityConfig는 OAuth2 · JWT 빈을 요구해 슬라이스에서 띄울 수 없으므로
     * 같은 규칙(csrf 끔 · STATELESS · 인증 필요)만 남긴다.
     */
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
