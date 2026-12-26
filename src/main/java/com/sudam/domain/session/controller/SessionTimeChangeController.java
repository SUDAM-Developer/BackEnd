package com.sudam.domain.session.controller;

import com.sudam.domain.session.dto.request.TimeChangeRequest;
import com.sudam.domain.session.dto.response.TimeChangeOptionsResponse;
import com.sudam.domain.session.dto.response.TimeChangeResponse;
import com.sudam.domain.session.exception.code.SessionSuccessCode;
import com.sudam.domain.session.service.LessonRef;
import com.sudam.domain.session.service.SessionTimeChangeService;
import com.sudam.global.ApiResponse;
import com.sudam.global.exception.ProjectException;
import com.sudam.global.exception.code.GeneralErrorCode;
import com.sudam.global.security.oauth2.CustomOAuth2User;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;

@Tag(name = "수업", description = "휴강 · 수업 시간 바꾸기 API")
@RestController
@RequiredArgsConstructor
public class SessionTimeChangeController {

    private final SessionTimeChangeService timeChangeService;

    @Operation(summary = "바꿀 수 있는 시간",
            description = "T-35 시간 칩. 09:00~22:00 30분 단위에서 지금 시각 · 같은 날 다른 수업과 겹치는 시각 · 오늘이면 지난 시각을 뺀다. "
                    + "hasAcceptedParent가 false면 시트 대신 '학부모님이 초대를 수락하면 보낼 수 있어요'.")
    @GetMapping("/api/v1/tutorings/{tutoringId}/time-change-options")
    public ApiResponse<TimeChangeOptionsResponse> options(
            @AuthenticationPrincipal CustomOAuth2User principal,
            @PathVariable Long tutoringId,
            @RequestParam(required = false) Long sessionId,
            @RequestParam(required = false) Long scheduleId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate originalDate) {
        if (!LessonRef.isValid(sessionId, scheduleId, originalDate)) {
            throw new ProjectException(GeneralErrorCode.BAD_REQUEST);
        }
        return ApiResponse.onSuccess(SessionSuccessCode.TIME_CHANGE_OPTIONS_FOUND, timeChangeService.options(
                principal.getUserId(), tutoringId, new LessonRef(sessionId, scheduleId, originalDate)));
    }

    @Operation(summary = "수업 시간 바꾸기 요청",
            description = "[00:00로 바꾸고 카톡으로 알리기]. 회차는 아직 바뀌지 않는다(REQUESTED). 이어서 POST /shares "
                    + "(kind TIME_CHANGE, sourceId = timeChangeId)로 카톡을 열고, 보냈으면 apply를 부른다.")
    @PostMapping("/api/v1/tutorings/{tutoringId}/time-changes")
    public ResponseEntity<ApiResponse<TimeChangeResponse>> request(
            @AuthenticationPrincipal CustomOAuth2User principal,
            @PathVariable Long tutoringId,
            @Valid @RequestBody TimeChangeRequest request) {
        TimeChangeResponse response = timeChangeService.request(principal.getUserId(), tutoringId,
                request.toLessonRef(), request.startTime());
        return ResponseEntity
                .status(SessionSuccessCode.TIME_CHANGE_REQUESTED.getStatus())
                .body(ApiResponse.onSuccess(SessionSuccessCode.TIME_CHANGE_REQUESTED, response));
    }

    @Operation(summary = "수업 시간 바꾸기 반영 (보냈어요)",
            description = "카톡을 보낸 뒤 부른다. 검사를 다시 해서 통과하면 회차 시각을 바꾼다(APPLIED). 그사이 기록 · 휴강됐거나 "
                    + "다른 수업과 겹치면 반영하지 않고 요청을 취소한 채 409. 공유 창을 닫았으면 부르지 않는다('아직 안 바꿨어요'). "
                    + "카카오 웹훅이 먼저 반영했으면 반영 결과(APPLIED)를 그대로 돌려준다.")
    @PostMapping("/api/v1/time-changes/{timeChangeId}/apply")
    public ApiResponse<TimeChangeResponse> apply(@AuthenticationPrincipal CustomOAuth2User principal,
                                                 @PathVariable Long timeChangeId) {
        return ApiResponse.onSuccess(SessionSuccessCode.TIME_CHANGE_APPLIED,
                timeChangeService.apply(principal.getUserId(), timeChangeId));
    }
}
