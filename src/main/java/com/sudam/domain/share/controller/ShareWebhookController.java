package com.sudam.domain.share.controller;

import com.sudam.domain.share.dto.request.KakaoShareWebhookRequest;
import com.sudam.domain.share.exception.code.ShareSuccessCode;
import com.sudam.domain.share.service.ShareWebhookService;
import com.sudam.global.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "카카오톡 공유 웹훅", description = "카카오가 공유 메시지 전달 성공을 알려 주는 웹훅")
@RestController
@RequiredArgsConstructor
@RequestMapping("/webhooks")
public class ShareWebhookController {

    private final ShareWebhookService shareWebhookService;

    @Operation(summary = "카카오톡 공유 웹훅 수신",
            description = "카카오 서버가 호출한다 (프론트는 호출하지 않는다). Authorization: KakaoAK {대표 어드민 키}를 확인하고 "
                    + "본문의 shareId(serverCallbackArgs) 공유 기록을 SENT(WEBHOOK)로 바꾼다.")
    @PostMapping("/kakao-share")
    public ApiResponse<Void> receiveKakaoShare(
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorization,
            @RequestBody KakaoShareWebhookRequest request) {
        shareWebhookService.receive(authorization, request);
        return ApiResponse.onSuccess(ShareSuccessCode.WEBHOOK_RECEIVED);
    }
}
