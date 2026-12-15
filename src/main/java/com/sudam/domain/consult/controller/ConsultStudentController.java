package com.sudam.domain.consult.controller;

import com.sudam.domain.consult.dto.request.ConsultStudentRequest;
import com.sudam.domain.consult.dto.response.ConsultStudentResponse;
import com.sudam.domain.consult.dto.response.ConsultStudentSaveResponse;
import com.sudam.domain.consult.exception.code.ConsultSuccessCode;
import com.sudam.domain.consult.service.ConsultStudentService;
import com.sudam.global.ApiResponse;
import com.sudam.global.idempotency.Idempotent;
import com.sudam.global.idempotency.IdempotencyInterceptor;
import com.sudam.global.security.oauth2.CustomOAuth2User;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.enums.ParameterIn;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "상담 학생", description = "첫 과외 준비 ② 학생 정보 넣기 (T-26) API")
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/consult-students")
public class ConsultStudentController {

    private final ConsultStudentService consultStudentService;

    @Operation(summary = "상담 학생 정보 저장",
            description = "T-26 [커리큘럼 초안 받기]를 누르면 먼저 저장한다(이미 저장한 학생이면 PATCH). "
                    + "필수 7개(이름 · 학년 · 과목 · 성적 · 목표 · 기간 · 횟수), 기타는 입력칸 필수.")
    @Parameter(name = IdempotencyInterceptor.HEADER, in = ParameterIn.HEADER, required = true,
            description = "중복 저장을 막는 멱등 키(UUID). 재시도에는 같은 값을 보낸다.",
            schema = @Schema(type = "string", format = "uuid"))
    @Idempotent
    @PostMapping
    public ResponseEntity<ApiResponse<ConsultStudentSaveResponse>> create(
            @AuthenticationPrincipal CustomOAuth2User principal, @Valid @RequestBody ConsultStudentRequest request) {
        ConsultStudentSaveResponse response = consultStudentService.create(principal.getUserId(), request);
        return ResponseEntity
                .status(ConsultSuccessCode.CONSULT_STUDENT_CREATED.getStatus())
                .body(ApiResponse.onSuccess(ConsultSuccessCode.CONSULT_STUDENT_CREATED, response));
    }

    @Operation(summary = "상담 학생 정보 조회",
            description = "T-26을 다시 열 때 칩과 입력칸을 채우는 값. 없거나 내 상담 학생이 아니면 CONSULT404_1.")
    @GetMapping("/{consultStudentId}")
    public ApiResponse<ConsultStudentResponse> get(@AuthenticationPrincipal CustomOAuth2User principal,
                                                   @PathVariable Long consultStudentId) {
        return ApiResponse.onSuccess(ConsultSuccessCode.CONSULT_STUDENT_FOUND,
                consultStudentService.get(principal.getUserId(), consultStudentId));
    }

    @Operation(summary = "상담 학생 정보 수정",
            description = "전체 덮어쓰기(본문은 저장과 같음). 이미 받은 커리큘럼은 그대로다. "
                    + "과외로 만든 뒤면 CONSULT409_1.")
    @PatchMapping("/{consultStudentId}")
    public ApiResponse<ConsultStudentSaveResponse> update(@AuthenticationPrincipal CustomOAuth2User principal,
                                                          @PathVariable Long consultStudentId,
                                                          @Valid @RequestBody ConsultStudentRequest request) {
        return ApiResponse.onSuccess(ConsultSuccessCode.CONSULT_STUDENT_UPDATED,
                consultStudentService.update(principal.getUserId(), consultStudentId, request));
    }
}
