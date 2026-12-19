package com.sudam.domain.user.event;

import com.sudam.domain.user.enums.Provider;
import com.sudam.global.kakao.KakaoUnlinkClient;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * 탈퇴가 커밋된 뒤 카카오 연결을 끊는다 (1.2.3 [탈퇴하기]의 '카카오 연결 끊기').
 * 커밋 뒤라 DB 트랜잭션 안에서 외부 API를 기다리지 않고, 카카오 호출이 실패해도 탈퇴는 되돌아가지 않는다.
 */
@Component
@RequiredArgsConstructor
public class UserWithdrawnListener {

    private final KakaoUnlinkClient kakaoUnlinkClient;

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void unlinkSocialAccount(UserWithdrawnEvent event) {
        if (event.provider() == Provider.KAKAO) {
            kakaoUnlinkClient.unlink(event.providerId());
        }
    }
}
