package com.sudam.domain.record.controller;

import com.sudam.domain.record.dto.request.UpdateRecordRequest;
import com.sudam.domain.record.dto.response.UpdateRecordResponse;
import com.sudam.domain.record.exception.code.RecordSuccessCode;
import com.sudam.domain.record.service.TutoringRecordService;
import com.sudam.global.ApiResponse;
import com.sudam.global.security.oauth2.CustomOAuth2User;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "수업 기록", description = "수업 기록 API")
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/sessions/{sessionId}")
public class SessionRecordController {

    private final TutoringRecordService tutoringRecordService;

    @Operation(summary = "수업 기록 수정",
            description = "기록한 회차의 기록 · 진도를 통째로 바꾼다. 회차 날짜 · 인정 여부 · 사이클은 바꾸지 않는다. "
                    + "기록하지 않은 회차면 RECORD409_6, 종료한 과외의 기록이면 TUTORING409_2.")
    @PutMapping("/record")
    public ApiResponse<UpdateRecordResponse> update(@AuthenticationPrincipal CustomOAuth2User principal,
                                                    @PathVariable Long sessionId,
                                                    @Valid @RequestBody UpdateRecordRequest request) {
        return ApiResponse.onSuccess(RecordSuccessCode.RECORD_UPDATED,
                tutoringRecordService.update(principal.getUserId(), sessionId, request));
    }
}
