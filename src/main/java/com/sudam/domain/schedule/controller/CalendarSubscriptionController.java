package com.sudam.domain.schedule.controller;

import com.sudam.domain.schedule.dto.response.CalendarSubscriptionResponse;
import com.sudam.domain.schedule.exception.code.ScheduleSuccessCode;
import com.sudam.domain.schedule.service.CalendarSubscriptionService;
import com.sudam.global.ApiResponse;
import com.sudam.global.security.oauth2.CustomOAuth2User;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "일정", description = "일정 탭 달력 · 날짜별 목록 · 홈 오늘 수업 API")
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/calendar-subscriptions/me")
public class CalendarSubscriptionController {

    private final CalendarSubscriptionService calendarSubscriptionService;

    @Operation(summary = "내 캘린더 구독 주소",
            description = "T-36 '내 캘린더에 추가'. 살아 있는 주소가 있으면 그대로, 없으면 새로 발급한다. "
                    + "구글은 googleUrl, 애플은 webcalUrl을 연다.")
    @PostMapping
    public ApiResponse<CalendarSubscriptionResponse> current(@AuthenticationPrincipal CustomOAuth2User principal) {
        return ApiResponse.onSuccess(ScheduleSuccessCode.CALENDAR_SUBSCRIPTION_FOUND,
                calendarSubscriptionService.current(principal.getUserId()));
    }

    @Operation(summary = "캘린더 구독 주소 재발급", description = "기존 주소를 폐기(이후 404)하고 새로 발급한다.")
    @PostMapping("/reissue")
    public ApiResponse<CalendarSubscriptionResponse> reissue(@AuthenticationPrincipal CustomOAuth2User principal) {
        return ApiResponse.onSuccess(ScheduleSuccessCode.CALENDAR_SUBSCRIPTION_REISSUED,
                calendarSubscriptionService.reissue(principal.getUserId()));
    }
}
