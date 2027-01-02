package com.sudam.domain.makeup.controller;

import com.sudam.domain.makeup.dto.request.CreateMakeupRequest;
import com.sudam.domain.makeup.dto.request.ResendMakeupRequest;
import com.sudam.domain.makeup.dto.response.CreateMakeupResponse;
import com.sudam.domain.makeup.exception.code.MakeupSuccessCode;
import com.sudam.domain.makeup.service.MakeupRequestService;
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
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "휴강 · 보강", description = "휴강 · 보강 API")
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/tutorings/{tutoringId}")
public class MakeupRequestController {

    private final MakeupRequestService makeupRequestService;

    @Operation(summary = "보강 요청 보내기",
            description = "선생님이 고른 후보 1~3개로 보강 요청을 만든다. 휴강 전 회차면 '선생님 사정' 휴강도 함께 저장하고, "
                    + "이미 휴강한 미인정 회차면 휴강은 그대로 둔다. 응답의 makeupRequestId로 카톡 공유(POST /shares, kind = MAKEUP)를 부른다. "
                    + "학부모가 초대를 수락하기 전이어도 보낼 수 있고, 카톡을 받을 수 있는 학부모가 없을 때만 MAKEUP409_2.")
    @PostMapping("/makeup-requests")
    public ResponseEntity<ApiResponse<CreateMakeupResponse>> create(
            @AuthenticationPrincipal CustomOAuth2User principal,
            @PathVariable Long tutoringId,
            @Valid @RequestBody CreateMakeupRequest request) {
        CreateMakeupResponse response = makeupRequestService.create(principal.getUserId(), tutoringId,
                request.toLessonRef(), request.candidates());
        return ResponseEntity
                .status(MakeupSuccessCode.MAKEUP_REQUESTED.getStatus())
                .body(ApiResponse.onSuccess(MakeupSuccessCode.MAKEUP_REQUESTED, response));
    }

    @Operation(summary = "보강 후보 다시 보내기",
            description = "학부모가 다른 날짜를 요청했거나 후보가 모두 지난 보강 요청의 후보를 새로 고른 후보로 바꾸고 선택 대기로 돌린다. "
                    + "요청 ID는 그대로라 같은 makeupRequestId로 카톡 공유(POST /shares, kind = MAKEUP)를 다시 부른다.")
    @PutMapping("/makeup-requests/{makeupRequestId}/candidates")
    public ApiResponse<Void> resend(
            @AuthenticationPrincipal CustomOAuth2User principal,
            @PathVariable Long tutoringId,
            @PathVariable Long makeupRequestId,
            @Valid @RequestBody ResendMakeupRequest request) {
        makeupRequestService.resend(principal.getUserId(), tutoringId, makeupRequestId, request.candidates());
        return ApiResponse.onSuccess(MakeupSuccessCode.MAKEUP_CANDIDATES_RESENT);
    }
}
