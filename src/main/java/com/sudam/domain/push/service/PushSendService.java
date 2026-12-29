package com.sudam.domain.push.service;

import com.sudam.domain.push.entity.PushToken;
import com.sudam.domain.push.repository.PushTokenRepository;
import com.sudam.global.fcm.FcmClient;
import com.sudam.global.fcm.FcmSendResult;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * 선생님 웹 푸시 발송 진입점. 이벤트 알림(#162) · 스케줄 알림(#163)이 이 서비스를 부른다.
 *
 * <p>FCM 호출은 외부 API라 트랜잭션을 걸지 않는다. 무효 토큰 해제만 PushTokenService의 트랜잭션에서 한다.
 */
@Service
@RequiredArgsConstructor
public class PushSendService {

    private final PushTokenRepository pushTokenRepository;
    private final PushTokenService pushTokenService;
    private final FcmClient fcmClient;

    /***
     * 함수 기능: 선생님의 해제되지 않은 모든 기기에 푸시를 보내고, FCM이 무효라고 답한 토큰은 해제한다.
     *          토큰이 없으면 아무것도 하지 않는다.
     * @param userId 선생님 (= users.id)
     * @param title  알림 제목
     * @param body   알림 본문
     * @param url    알림을 누르면 열 앱 화면 경로
     * @return 기기 하나에라도 보냈으면 true. 토큰이 없거나 키가 없거나 모두 실패하면 false
     */
    public boolean send(Long userId, String title, String body, String url) {
        List<String> tokens = pushTokenRepository.findAllByUserIdAndRevokedAtIsNull(userId).stream()
                .map(PushToken::getToken)
                .toList();
        if (tokens.isEmpty()) {
            return false;
        }

        FcmSendResult result = fcmClient.send(tokens, title, body, url);
        if (!result.invalidTokens().isEmpty()) {
            pushTokenService.revokeInvalid(userId, result.invalidTokens());
        }
        return result.isDelivered();
    }
}
