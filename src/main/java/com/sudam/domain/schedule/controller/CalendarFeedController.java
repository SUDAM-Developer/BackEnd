package com.sudam.domain.schedule.controller;

import com.sudam.domain.schedule.service.CalendarFeedService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;

/**
 * 캘린더 앱이 가져가는 ICS 피드. 로그인 없이 토큰으로 연다.
 * 캘린더 앱이 읽는 파일이라 ApiResponse로 감싸지 않는다 (에러는 다른 API와 같은 JSON 404).
 */
@Tag(name = "일정", description = "일정 탭 달력 · 날짜별 목록 · 홈 오늘 수업 API")
@RestController
@RequiredArgsConstructor
public class CalendarFeedController {

    private static final MediaType TEXT_CALENDAR = new MediaType("text", "calendar", StandardCharsets.UTF_8);

    private final CalendarFeedService calendarFeedService;

    @Operation(summary = "캘린더 구독 피드 (ICS)",
            description = "과거 4주 ~ 미래 8주 수업 · 휴강 · 보강과 선생님 일정. 없거나 폐기된 토큰이면 SCHEDULE404_4.")
    @GetMapping("/cal/{token}.ics")
    public ResponseEntity<String> feed(@PathVariable String token) {
        return ResponseEntity.ok()
                .contentType(TEXT_CALENDAR)
                .cacheControl(CacheControl.noCache())
                .body(calendarFeedService.feed(token));
    }
}
