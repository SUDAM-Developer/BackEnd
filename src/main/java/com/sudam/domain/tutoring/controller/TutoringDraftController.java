package com.sudam.domain.tutoring.controller;

import com.sudam.domain.tutoring.dto.request.TutoringCreateRequest;
import com.sudam.domain.tutoring.dto.response.TutoringDraftResponse;
import com.sudam.domain.tutoring.dto.response.TutoringDraftSaveResponse;
import com.sudam.domain.tutoring.exception.code.TutoringSuccessCode;
import com.sudam.domain.tutoring.service.TutoringDraftService;
import com.sudam.global.ApiResponse;
import com.sudam.global.security.oauth2.CustomOAuth2User;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "과외", description = "과외 생성 · 조회 API")
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/tutoring-drafts")
public class TutoringDraftController {

    private final TutoringDraftService tutoringDraftService;

    @Operation(summary = "과외 임시 저장 + 구독 입금 확인 요청",
            description = "두 번째 학생 구독 시트(T-33)의 [입금했어요]. 과외 만들기와 같은 본문을 저장(선생님당 1건, 덮어씀)하고 "
                    + "구독 결제 요청(승인 대기)을 만든다. 구독이 필요 없으면 TUTORING409_1, 이미 승인 대기면 TUTORING402_2.")
    @PostMapping
    public ResponseEntity<ApiResponse<TutoringDraftSaveResponse>> save(
            @AuthenticationPrincipal CustomOAuth2User principal,
            @Valid @RequestBody TutoringCreateRequest request) {
        TutoringDraftSaveResponse response = tutoringDraftService.save(principal.getUserId(), request);
        return ResponseEntity
                .status(TutoringSuccessCode.DRAFT_SAVED.getStatus())
                .body(ApiResponse.onSuccess(TutoringSuccessCode.DRAFT_SAVED, response));
    }

    @Operation(summary = "저장해 둔 과외",
            description = "학생 탭 맨 위 카드. 저장본이 없으면 result가 null. APPROVED면 payload에 draftId를 붙여 POST /tutorings로 만든다.")
    @GetMapping("/current")
    public ApiResponse<TutoringDraftResponse> current(@AuthenticationPrincipal CustomOAuth2User principal) {
        return ApiResponse.onSuccess(TutoringSuccessCode.DRAFT_FOUND, tutoringDraftService.current(principal.getUserId()));
    }

    @Operation(summary = "저장해 둔 과외 지우기",
            description = "학생 탭 '저장해 둔 과외' 카드의 [지우기]. 저장본만 지우고 구독 결제 요청은 남긴다(승인되면 구독만 시작). "
                    + "없거나 남의 것 · 이미 사용한 저장본이면 TUTORING404_3.")
    @DeleteMapping("/{draftId}")
    public ApiResponse<Void> delete(@AuthenticationPrincipal CustomOAuth2User principal,
                                    @PathVariable Long draftId) {
        tutoringDraftService.delete(principal.getUserId(), draftId);
        return ApiResponse.onSuccess(TutoringSuccessCode.DRAFT_DELETED);
    }
}
