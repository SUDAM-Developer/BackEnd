package com.sudam.global.fcm;

import java.util.List;

// FCM 발송 결과. 부른 쪽이 '실제로 간 알림'만 기록할 수 있게 성공 수를 함께 돌려준다.
public record FcmSendResult(
        int successCount,          // 발송에 성공한 기기 수
        List<String> invalidTokens // FCM이 UNREGISTERED로 답한 토큰 (해제 대상)
) {

    public FcmSendResult {
        invalidTokens = List.copyOf(invalidTokens);
    }

    // 키가 없거나 FCM 호출 자체가 실패해 한 건도 보내지 못함
    public static FcmSendResult notSent() {
        return new FcmSendResult(0, List.of());
    }

    public boolean isDelivered() {
        return successCount > 0;
    }
}
