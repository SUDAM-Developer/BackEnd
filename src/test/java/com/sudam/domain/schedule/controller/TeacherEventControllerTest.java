package com.sudam.domain.schedule.controller;

import com.sudam.domain.schedule.dto.request.TeacherEventRequest;
import com.sudam.domain.schedule.dto.response.CalendarSubscriptionResponse;
import com.sudam.domain.schedule.dto.response.TeacherEventResponse;
import com.sudam.domain.schedule.enums.EventCategory;
import com.sudam.domain.schedule.exception.ScheduleException;
import com.sudam.domain.schedule.exception.code.ScheduleErrorCode;
import com.sudam.domain.schedule.service.CalendarFeedService;
import com.sudam.domain.schedule.service.CalendarSubscriptionService;
import com.sudam.domain.schedule.service.TeacherEventService;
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

import java.time.LocalDate;
import java.time.LocalDateTime;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.never;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest({TeacherEventController.class, CalendarSubscriptionController.class, CalendarFeedController.class})
@Import(TeacherEventControllerTest.TestSecurityConfig.class)
@DisplayName("선생님 일정 · 캘린더 구독 컨트롤러 요청 바인딩 · 응답 형식")
class TeacherEventControllerTest {

    private static final Long TEACHER_ID = 1L;
    private static final String BODY = """
            { "category": "EXAM", "tutoringId": 31, "date": "2026-12-18", "memo": "기말고사", "shareWithParent": true }
            """;

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean private TeacherEventService teacherEventService;
    @MockitoBean private CalendarSubscriptionService calendarSubscriptionService;
    @MockitoBean private CalendarFeedService calendarFeedService;

    private static TeacherEventResponse response() {
        return new TeacherEventResponse(70L, EventCategory.EXAM, null, "학교 시험", 31L, "윤서아",
                LocalDate.of(2026, 12, 18), "기말고사", true);
    }

    @Test
    @DisplayName("일정 추가는 201 · SCHEDULE201_1이고 종류 이름을 함께 준다")
    void 추가() throws Exception {
        // given
        given(teacherEventService.create(eq(TEACHER_ID), any())).willReturn(response());

        // when & then
        mockMvc.perform(post("/api/v1/events").contentType(MediaType.APPLICATION_JSON).content(BODY).with(teacher()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.code").value("SCHEDULE201_1"))
                .andExpect(jsonPath("$.result.eventId").value(70))
                .andExpect(jsonPath("$.result.categoryName").value("학교 시험"))
                .andExpect(jsonPath("$.result.shareWithParent").value(true));
    }

    @Test
    @DisplayName("'학생 없이'인데 공유를 켜거나, 메모가 40자를 넘거나, 날짜가 없으면 400이다")
    void 검증() throws Exception {
        String noStudent = BODY.replace("\"tutoringId\": 31", "\"tutoringId\": null");
        String longMemo = BODY.replace("기말고사", "가".repeat(41));
        String noDate = BODY.replace("\"date\": \"2026-12-18\", ", "");

        mockMvc.perform(post("/api/v1/events").contentType(MediaType.APPLICATION_JSON).content(noStudent)
                        .with(teacher()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.result.shareTargetValid").exists());
        mockMvc.perform(post("/api/v1/events").contentType(MediaType.APPLICATION_JSON).content(longMemo)
                        .with(teacher()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.result.memo").exists());
        mockMvc.perform(post("/api/v1/events").contentType(MediaType.APPLICATION_JSON).content(noDate)
                        .with(teacher()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.result.date").exists());
        then(teacherEventService).should(never()).create(anyLong(), any());
    }

    @Test
    @DisplayName("'기타' 내용은 20자까지 받고 21자면 400이다")
    void 기타_글자_수() throws Exception {
        // given
        String etc = "{ \"category\": \"ETC\", \"categoryOther\": \"%s\", \"date\": \"2026-12-18\", \"shareWithParent\": false }";
        TeacherEventRequest max = new TeacherEventRequest(EventCategory.ETC, "가".repeat(20), null,
                LocalDate.of(2026, 12, 18), null, false);
        given(teacherEventService.create(TEACHER_ID, max)).willReturn(new TeacherEventResponse(71L,
                EventCategory.ETC, "가".repeat(20), "가".repeat(20), null, null, LocalDate.of(2026, 12, 18), null, false));

        // when & then
        mockMvc.perform(post("/api/v1/events").contentType(MediaType.APPLICATION_JSON)
                        .content(etc.formatted("가".repeat(20))).with(teacher()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.result.categoryOther").value("가".repeat(20)));
        mockMvc.perform(post("/api/v1/events").contentType(MediaType.APPLICATION_JSON)
                        .content(etc.formatted("가".repeat(21))).with(teacher()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.result.categoryOther").exists());
    }

    @Test
    @DisplayName("링크 없는 학생에게 공유하면 409 · SCHEDULE409_1")
    void 링크_없음() throws Exception {
        // given
        given(teacherEventService.create(eq(TEACHER_ID), any()))
                .willThrow(new ScheduleException(ScheduleErrorCode.PARENT_LINK_REQUIRED));

        // when & then
        mockMvc.perform(post("/api/v1/events").contentType(MediaType.APPLICATION_JSON).content(BODY).with(teacher()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("SCHEDULE409_1"));
    }

    @Test
    @DisplayName("수정은 SCHEDULE200_3, 삭제는 SCHEDULE200_4다")
    void 수정_삭제() throws Exception {
        // given
        given(teacherEventService.update(eq(TEACHER_ID), eq(70L), any())).willReturn(response());

        // when & then
        mockMvc.perform(put("/api/v1/events/70").contentType(MediaType.APPLICATION_JSON).content(BODY)
                        .with(teacher()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("SCHEDULE200_3"));
        mockMvc.perform(delete("/api/v1/events/70").with(teacher()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("SCHEDULE200_4"));
        then(teacherEventService).should().delete(TEACHER_ID, 70L);
    }

    @Test
    @DisplayName("구독 주소는 SCHEDULE200_5, 재발급은 SCHEDULE200_6이다")
    void 구독_주소() throws Exception {
        // given
        CalendarSubscriptionResponse subscription = new CalendarSubscriptionResponse(
                "https://api.sudam.app/cal/tok.ics", "webcal://api.sudam.app/cal/tok.ics",
                "https://calendar.google.com/calendar/r?cid=webcal%3A%2F%2Fapi.sudam.app%2Fcal%2Ftok.ics",
                LocalDateTime.of(2026, 12, 14, 15, 0));
        given(calendarSubscriptionService.current(TEACHER_ID)).willReturn(subscription);
        given(calendarSubscriptionService.reissue(TEACHER_ID)).willReturn(subscription);

        // when & then
        mockMvc.perform(post("/api/v1/calendar-subscriptions/me").with(teacher()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("SCHEDULE200_5"))
                .andExpect(jsonPath("$.result.webcalUrl").value("webcal://api.sudam.app/cal/tok.ics"));
        mockMvc.perform(post("/api/v1/calendar-subscriptions/me/reissue").with(teacher()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("SCHEDULE200_6"));
    }

    @Test
    @DisplayName("ICS 피드는 text/calendar 본문 그대로, 없는 토큰은 404 JSON이다")
    void 피드() throws Exception {
        // given
        given(calendarFeedService.feed("tok")).willReturn("BEGIN:VCALENDAR\r\nEND:VCALENDAR\r\n");
        given(calendarFeedService.feed("nope")).willThrow(new ScheduleException(ScheduleErrorCode.CALENDAR_NOT_FOUND));

        // when & then
        mockMvc.perform(get("/cal/tok.ics").with(teacher()))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Type", "text/calendar;charset=UTF-8"))
                .andExpect(content().string("BEGIN:VCALENDAR\r\nEND:VCALENDAR\r\n"));
        mockMvc.perform(get("/cal/nope.ics").with(teacher()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("SCHEDULE404_4"));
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
