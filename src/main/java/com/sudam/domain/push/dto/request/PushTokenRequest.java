package com.sudam.domain.push.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record PushTokenRequest(

        @NotBlank(message = "푸시 토큰을 보내 주세요.")
        @Size(max = 255, message = "푸시 토큰은 255자 이하여야 합니다.")
        String token // FCM 등록 토큰
) {}
