package com.sudam.domain.record.controller;

import com.sudam.domain.record.dto.request.RecordFormRequest;
import com.sudam.domain.record.dto.request.SaveRecordRequest;
import com.sudam.domain.record.dto.response.RecordFormResponse;
import com.sudam.domain.record.dto.response.SaveRecordResponse;
import com.sudam.domain.record.exception.code.RecordSuccessCode;
import com.sudam.domain.record.service.RecordFormService;
import com.sudam.domain.record.service.TutoringRecordService;
import com.sudam.global.ApiResponse;
import com.sudam.global.security.oauth2.CustomOAuth2User;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "수업 기록", description = "수업 기록 API")
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/tutorings/{tutoringId}")
public class TutoringRecordController {

    private final TutoringRecordService tutoringRecordService;
    private final RecordFormService recordFormService;

    @Operation(summary = "회차 기록 화면 조회",
            description = "기록할 회차의 기록 화면 정보를 돌려준다. sessionId(저장된 보강 · 시간 변경 회차) 또는 "
                    + "(scheduleId, originalDate)(저장 전 정규 회차) 중 하나만 보낸다. "
                    + "date만 보내면 그 날짜의 추가 회차 기준으로 열고, 그날 기록한 회차(sameDayRecordSessionId)와 "
                    + "±3일 안 가장 가까운 미기록 정규 회차(nearbyLesson)를 함께 준다. "
                    + "지난 진도 · 숙제는 이 회차 날짜보다 앞선 기록 기준이고, 앞선 기록이 없는 교재는 교재의 시작 진도를 준다. "
                    + "종료한 과외는 기록한 회차만 sessionId로 보기로 열린다.")
    @GetMapping("/record-form")
    public ApiResponse<RecordFormResponse> getRecordForm(
            @AuthenticationPrincipal CustomOAuth2User principal,
            @PathVariable Long tutoringId,
            @Valid @ModelAttribute RecordFormRequest request) {
        RecordFormResponse response = request.date() == null
                ? recordFormService.getRecordForm(principal.getUserId(), tutoringId, request.toLessonRef())
                : recordFormService.getRecordFormByDate(principal.getUserId(), tutoringId, request.date());
        return ApiResponse.onSuccess(RecordSuccessCode.RECORD_FORM_FOUND, response);
    }

    @Operation(summary = "수업 기록 저장",
            description = "반복 일정의 수업 한 회차를 기록하고 사이클 진행 현황을 돌려준다. "
                    + "이미 기록한 수업이면 RECORD409_1. 인정 회차가 정산 회차에 닿으면 같은 트랜잭션에서 정산하고 settlement에 사이클 · 리포트 · 청구 ID를 담는다.")
    @PostMapping("/records")
    public ResponseEntity<ApiResponse<SaveRecordResponse>> save(@AuthenticationPrincipal CustomOAuth2User principal,
                                                               @PathVariable Long tutoringId,
                                                               @Valid @RequestBody SaveRecordRequest request) {
        SaveRecordResponse response = tutoringRecordService.save(principal.getUserId(), tutoringId, request);
        return ResponseEntity
                .status(RecordSuccessCode.RECORD_SAVED.getStatus())
                .body(ApiResponse.onSuccess(RecordSuccessCode.RECORD_SAVED, response));
    }
}
