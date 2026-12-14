package com.sudam.domain.schedule.controller;

import com.sudam.domain.schedule.dto.request.TeacherEventRequest;
import com.sudam.domain.schedule.dto.response.TeacherEventResponse;
import com.sudam.domain.schedule.exception.code.ScheduleSuccessCode;
import com.sudam.domain.schedule.service.TeacherEventService;
import com.sudam.global.ApiResponse;
import com.sudam.global.security.oauth2.CustomOAuth2User;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "일정", description = "일정 탭 달력 · 날짜별 목록 · 홈 오늘 수업 API")
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/events")
public class TeacherEventController {

    private final TeacherEventService teacherEventService;

    @Operation(summary = "일정 추가",
            description = "일정 탭 [＋] 시트(5.1.3). tutoringId가 null이면 '학생 없이'. 공유는 학부모 링크가 있는 학생만 "
                    + "(없으면 SCHEDULE409_1), 켜면 발송 기록 '일정 공유'를 남긴다.")
    @PostMapping
    public ResponseEntity<ApiResponse<TeacherEventResponse>> create(
            @AuthenticationPrincipal CustomOAuth2User principal,
            @Valid @RequestBody TeacherEventRequest request) {
        TeacherEventResponse response = teacherEventService.create(principal.getUserId(), request);
        return ResponseEntity
                .status(ScheduleSuccessCode.EVENT_CREATED.getStatus())
                .body(ApiResponse.onSuccess(ScheduleSuccessCode.EVENT_CREATED, response));
    }

    @Operation(summary = "일정 수정", description = "모든 값을 다시 보낸다. 공유가 새로 켜지면 발송 기록을 남긴다.")
    @PutMapping("/{eventId}")
    public ApiResponse<TeacherEventResponse> update(@AuthenticationPrincipal CustomOAuth2User principal,
                                                    @PathVariable Long eventId,
                                                    @Valid @RequestBody TeacherEventRequest request) {
        return ApiResponse.onSuccess(ScheduleSuccessCode.EVENT_UPDATED,
                teacherEventService.update(principal.getUserId(), eventId, request));
    }

    @Operation(summary = "일정 삭제", description = "달력 · 캘린더 피드 · 학부모 링크에서 사라진다.")
    @DeleteMapping("/{eventId}")
    public ApiResponse<Void> delete(@AuthenticationPrincipal CustomOAuth2User principal,
                                    @PathVariable Long eventId) {
        teacherEventService.delete(principal.getUserId(), eventId);
        return ApiResponse.onSuccess(ScheduleSuccessCode.EVENT_DELETED, null);
    }
}
