package com.sudam.domain.share.controller;

import com.sudam.domain.share.dto.request.CreateShareRequest;
import com.sudam.domain.share.dto.response.ShareHistoryResponse;
import com.sudam.domain.share.dto.response.ShareResponse;
import com.sudam.domain.share.dto.response.ShareSentResponse;
import com.sudam.domain.share.enums.ShareHistoryTab;
import com.sudam.domain.share.exception.code.ShareSuccessCode;
import com.sudam.domain.share.service.ShareService;
import com.sudam.global.ApiResponse;
import com.sudam.global.security.oauth2.CustomOAuth2User;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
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

@Tag(name = "카카오톡 공유", description = "카카오톡 공유 정보 생성 · 보냄 처리 · 발송 기록")
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/shares")
public class ShareController {

    private final ShareService shareService;

    @Operation(summary = "공유 정보 생성",
            description = "카카오톡 공유 창을 열기 직전에 호출한다. 받는 사람의 링크 URL과 메시지 제목 · 설명 · 버튼 문구를 돌려주고 "
                    + "공유 기록을 REQUESTED로 남긴다. 보낸 뒤에는 정산 리포트 · 입금 안내 다시 · 시간 변경이면 각자의 확인 API를, "
                    + "그 외 종류면 공유 보냄 처리(POST /shares/{shareId}/sent)를 호출한다.")
    @PostMapping
    public ResponseEntity<ApiResponse<ShareResponse>> create(@AuthenticationPrincipal CustomOAuth2User principal,
                                                             @Valid @RequestBody CreateShareRequest request) {
        ShareResponse response = shareService.create(principal.getUserId(), request);
        return ResponseEntity
                .status(ShareSuccessCode.SHARE_CREATED.getStatus())
                .body(ApiResponse.onSuccess(ShareSuccessCode.SHARE_CREATED, response));
    }

    @Operation(summary = "공유 보냄 처리",
            description = "카카오톡 공유 창에서 보낸 뒤 [보냈어요]를 누르면 호출한다. 공유 정보 생성 응답의 shareId 기록을 "
                    + "SENT로 바꾼다. INVITE · INVITE_RESEND · FIRST_INVOICE · LESSON_UPDATE · HOMEWORK · MAKEUP만 처리하고, "
                    + "정산 리포트 · 입금 안내 다시 · 시간 변경은 각자의 확인 API를 호출한다. 이미 보낸 기록이면 그대로 200을 돌려준다.")
    @PostMapping("/{shareId}/sent")
    public ApiResponse<ShareSentResponse> markSent(@AuthenticationPrincipal CustomOAuth2User principal,
                                                   @PathVariable Long shareId) {
        return ApiResponse.onSuccess(ShareSuccessCode.SHARE_SENT, shareService.markSent(principal.getUserId(), shareId));
    }

    @Operation(summary = "발송 기록 조회",
            description = "설정 > 발송 기록의 탭별 목록을 최신순으로 준다. "
                    + "SENT(보냄) = 보냈고 아직 확인 안 함, CONFIRMED(확인함) = 받는 사람이 링크를 열어 확인함"
                    + "(정산 리포트 열람 · 초대 수락 · 보강 답변), NOT_SENT(발송 전) = 공유 창만 열고 보낸 것이 확인되지 않음. "
                    + "예약됨 탭은 예약 발송이 없어 조회하지 않는다.")
    @GetMapping
    public ApiResponse<ShareHistoryResponse> findHistory(
            @AuthenticationPrincipal CustomOAuth2User principal,
            @RequestParam ShareHistoryTab tab,
            @RequestParam(defaultValue = "0") @Min(value = 0, message = "page는 0 이상이어야 합니다.") int page,
            @RequestParam(defaultValue = "20") @Min(value = 1, message = "size는 1 이상이어야 합니다.")
            @Max(value = 50, message = "size는 50 이하여야 합니다.") int size) {
        return ApiResponse.onSuccess(ShareSuccessCode.SHARE_HISTORY_FOUND,
                shareService.findHistory(principal.getUserId(), tab, page, size));
    }
}
