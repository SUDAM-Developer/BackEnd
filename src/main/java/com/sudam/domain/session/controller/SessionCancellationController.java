package com.sudam.domain.session.controller;

import com.sudam.domain.session.dto.request.CancelSessionRequest;
import com.sudam.domain.session.dto.response.CancelSessionResponse;
import com.sudam.domain.session.exception.code.SessionSuccessCode;
import com.sudam.domain.session.service.SessionCancelService;
import com.sudam.global.ApiResponse;
import com.sudam.global.security.oauth2.CustomOAuth2User;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "휴강 · 보강", description = "휴강 · 보강 API")
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/tutorings/{tutoringId}")
public class SessionCancellationController {

    private final SessionCancelService sessionCancelService;

    @Operation(summary = "휴강 저장",
            description = "회차 하나를 휴강으로 저장한다. sessionId 또는 (scheduleId, originalDate) 중 하나만 보낸다. "
                    + "학생 당일 취소이고 정책이 인정이면 인정 회차가 되고, 정산 회차에 닿으면 settlement에 정산 결과를 담는다.")
    @PostMapping("/cancellations")
    public ResponseEntity<ApiResponse<CancelSessionResponse>> cancel(
            @AuthenticationPrincipal CustomOAuth2User principal,
            @PathVariable Long tutoringId,
            @Valid @RequestBody CancelSessionRequest request) {
        CancelSessionResponse response = sessionCancelService.cancel(principal.getUserId(), tutoringId,
                request.toLessonRef(), request.cancelReason());
        return ResponseEntity
                .status(SessionSuccessCode.SESSION_CANCELED.getStatus())
                .body(ApiResponse.onSuccess(SessionSuccessCode.SESSION_CANCELED, response));
    }
}
