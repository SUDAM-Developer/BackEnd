package com.sudam.domain.push.controller;

import com.sudam.domain.push.dto.request.PushTokenRequest;
import com.sudam.domain.push.exception.code.PushSuccessCode;
import com.sudam.domain.push.service.PushTokenService;
import com.sudam.global.ApiResponse;
import com.sudam.global.security.oauth2.CustomOAuth2User;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "푸시", description = "선생님 웹 푸시 토큰 저장 · 해제 API")
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/push-tokens")
public class PushTokenController {

    private final PushTokenService pushTokenService;

    @Operation(summary = "푸시 토큰 저장",
            description = "T-28 [추가했어요 · 알림 허용하기]. 이 기기의 FCM 토큰을 저장한다. "
                    + "같은 토큰이면 등록 시각만 갱신하고, 해제했던 토큰이면 다시 켠다.")
    @PostMapping
    public ApiResponse<Void> register(@AuthenticationPrincipal CustomOAuth2User principal,
                                      @Valid @RequestBody PushTokenRequest request) {
        pushTokenService.register(principal.getUserId(), request.token());
        return ApiResponse.onSuccess(PushSuccessCode.TOKEN_REGISTERED);
    }

    @Operation(summary = "푸시 토큰 해제",
            description = "T-18 · T-28 [알림 끄기]. 이 기기의 토큰만 해제한다. 없거나 이미 해제된 토큰이어도 200.")
    @DeleteMapping
    public ApiResponse<Void> revoke(@AuthenticationPrincipal CustomOAuth2User principal,
                                    @Valid @RequestBody PushTokenRequest request) {
        pushTokenService.revoke(principal.getUserId(), request.token());
        return ApiResponse.onSuccess(PushSuccessCode.TOKEN_REVOKED);
    }
}
