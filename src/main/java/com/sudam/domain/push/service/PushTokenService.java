package com.sudam.domain.push.service;

import com.sudam.domain.push.entity.PushToken;
import com.sudam.domain.push.repository.PushTokenRepository;
import com.sudam.domain.user.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class PushTokenService {

    private final PushTokenRepository pushTokenRepository;
    private final UserRepository userRepository;
    private final Clock clock;

    /***
     * 함수 기능: 이 기기의 푸시 토큰을 저장한다. 이미 내 토큰이면 등록 시각만 갱신하고, 해제했던 토큰이면 다시 켠다.
     * @param userId 선생님 (= users.id)
     * @param token  FCM 등록 토큰
     */
    @Transactional
    public void register(Long userId, String token) {
        LocalDateTime now = LocalDateTime.now(clock);
        pushTokenRepository.findByUserIdAndToken(userId, token)
                .ifPresentOrElse(
                        pushToken -> pushToken.touch(now),
                        // 인증된 사용자라 행이 있으므로 조회 없이 FK만 채운다.
                        () -> pushTokenRepository.save(
                                PushToken.create(userRepository.getReferenceById(userId), token, now)));
    }

    /***
     * 함수 기능: 이 기기의 푸시 토큰만 해제한다. 다른 기기의 토큰은 그대로 둔다.
     *          없는 토큰이어도 아무것도 하지 않는다 (멱등).
     * @param userId 선생님 (= users.id)
     * @param token  FCM 등록 토큰
     */
    @Transactional
    public void revoke(Long userId, String token) {
        pushTokenRepository.findByUserIdAndToken(userId, token)
                .ifPresent(pushToken -> pushToken.revoke(LocalDateTime.now(clock)));
    }

    /***
     * 함수 기능: FCM이 무효라고 답한 토큰을 해제한다. 항상 새 트랜잭션에서 커밋한다.
     *          AFTER_COMMIT 리스너에서 불리면 이미 커밋된 트랜잭션에 참여해 변경이 사라지고,
     *          알림을 부른 쪽 트랜잭션이 롤백돼도 토큰이 무효인 것은 그대로이기 때문이다.
     * @param userId 선생님 (= users.id)
     * @param tokens 무효 토큰
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void revokeInvalid(Long userId, List<String> tokens) {
        LocalDateTime now = LocalDateTime.now(clock);
        // 한 선생님의 토큰은 기기 수만큼이라 건별로 찾아 해제한다.
        tokens.forEach(token -> pushTokenRepository.findByUserIdAndToken(userId, token)
                .ifPresent(pushToken -> pushToken.revoke(now)));
    }
}
