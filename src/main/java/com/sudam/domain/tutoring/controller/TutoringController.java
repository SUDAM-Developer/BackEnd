package com.sudam.domain.tutoring.controller;

import com.sudam.domain.tutoring.dto.request.TutoringCreateRequest;
import com.sudam.domain.tutoring.dto.response.LastAccountResponse;
import com.sudam.domain.tutoring.dto.response.TutoringCreateResponse;
import com.sudam.domain.tutoring.dto.response.TutoringDetailResponse;
import com.sudam.domain.tutoring.dto.response.TutoringListResponse;
import com.sudam.domain.tutoring.enums.TutoringListStatus;
import com.sudam.domain.tutoring.exception.code.TutoringSuccessCode;
import com.sudam.domain.tutoring.service.LastAccountService;
import com.sudam.domain.tutoring.service.TutoringCreateService;
import com.sudam.domain.tutoring.service.TutoringDetailService;
import com.sudam.domain.tutoring.service.TutoringListService;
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
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "과외", description = "과외 생성 · 조회 API")
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/tutorings")
public class TutoringController {

    private final TutoringCreateService tutoringCreateService;
    private final LastAccountService lastAccountService;
    private final TutoringListService tutoringListService;
    private final TutoringDetailService tutoringDetailService;

    @Operation(summary = "과외 만들기",
            description = "선생님이 학생 · 교재 · 일정 · 정산 · 계좌 · 알림 · 초대 정보를 한 번에 보내 과외를 만든다. "
                    + "선불이면 첫 청구서를 함께 발행하고, 참여자별 링크를 돌려준다.")
    @Parameter(name = IdempotencyInterceptor.HEADER, in = ParameterIn.HEADER, required = true,
            description = "중복 생성을 막는 멱등 키(UUID). 재시도에는 같은 값을 보낸다.",
            schema = @Schema(type = "string", format = "uuid"))
    @Idempotent
    @PostMapping
    public ResponseEntity<ApiResponse<TutoringCreateResponse>> create(@AuthenticationPrincipal CustomOAuth2User principal,
                                                                      @Valid @RequestBody TutoringCreateRequest request) {
        TutoringCreateResponse response = tutoringCreateService.create(principal.getUserId(), request);
        return ResponseEntity
                .status(TutoringSuccessCode.CREATED.getStatus())
                .body(ApiResponse.onSuccess(TutoringSuccessCode.CREATED, response));
    }

    // 계좌번호 전체를 돌려주므로 로그를 남기지 않는다.
    @Operation(summary = "지난 과외 계좌 조회",
            description = "선생님의 가장 최근 과외(삭제 제외, 종료 포함)의 최신 계좌를 돌려준다. "
                    + "과외 만들기 4/5를 미리 채우는 데 쓰며, 과외가 없으면 account가 null이다.")
    @GetMapping("/last-account")
    public ApiResponse<LastAccountResponse> findLastAccount(@AuthenticationPrincipal CustomOAuth2User principal) {
        return ApiResponse.onSuccess(TutoringSuccessCode.LAST_ACCOUNT_FOUND, lastAccountService.find(principal.getUserId()));
    }

    @Operation(summary = "학생 목록",
            description = "선생님의 과외(삭제 제외)를 학생 탭 카드 목록으로 돌려준다 (tutoringId 오름차순). "
                    + "activeCount는 status와 상관없이 수업 중 과외 수다.")
    @GetMapping
    public ApiResponse<TutoringListResponse> findAll(
            @AuthenticationPrincipal CustomOAuth2User principal,
            @Parameter(description = "ACTIVE(기본) · ENDED · ALL")
            @RequestParam(defaultValue = "ACTIVE") TutoringListStatus status) {
        return ApiResponse.onSuccess(TutoringSuccessCode.LIST_FOUND,
                tutoringListService.find(principal.getUserId(), status));
    }

    // 선생님 본인 계좌 전체 번호를 돌려주므로 로그를 남기지 않는다.
    @Operation(summary = "학생 상세",
            description = "학생 · 사이클 · 정산 조건(계좌 포함) · 교재 · 공유 설정 · 받는 사람 · 반복 일정 · 다음 수업과 진행 중 보강을 "
                    + "한 번에 돌려준다. 없거나 삭제됐거나 다른 선생님 과외면 TUTORING404_2.")
    @GetMapping("/{tutoringId}")
    public ApiResponse<TutoringDetailResponse> find(@AuthenticationPrincipal CustomOAuth2User principal,
                                                    @PathVariable Long tutoringId) {
        return ApiResponse.onSuccess(TutoringSuccessCode.DETAIL_FOUND,
                tutoringDetailService.get(principal.getUserId(), tutoringId));
    }
}
