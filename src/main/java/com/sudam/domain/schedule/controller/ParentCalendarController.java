package com.sudam.domain.schedule.controller;

import com.sudam.domain.schedule.dto.response.CalendarSubscriptionResponse;
import com.sudam.domain.schedule.exception.code.ScheduleSuccessCode;
import com.sudam.domain.schedule.service.CalendarSubscriptionService;
import com.sudam.global.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "학부모 링크", description = "카카오톡 링크로 여는 학부모 화면 API (로그인 없음, 링크 토큰이 열쇠)")
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/links")
public class ParentCalendarController {

    private final CalendarSubscriptionService calendarSubscriptionService;

    @Operation(summary = "학부모 캘린더 구독 주소",
            description = "L-07 [내 캘린더에 추가] (9.2.3). 살아 있는 주소가 있으면 그대로, 없으면 새로 발급한다. "
                    + "구글은 googleUrl, 애플은 webcalUrl을 연다. 수업 제목은 선생님 피드와 같은 '서아 영어 수업'. "
                    + "링크가 없거나 만료 · 폐기됐으면 PARTICIPANT404_1.")
    @PostMapping("/{token}/calendar-subscription")
    public ApiResponse<CalendarSubscriptionResponse> current(@PathVariable String token) {
        return ApiResponse.onSuccess(ScheduleSuccessCode.PARENT_CALENDAR_SUBSCRIPTION_FOUND,
                calendarSubscriptionService.currentForParent(token));
    }
}
