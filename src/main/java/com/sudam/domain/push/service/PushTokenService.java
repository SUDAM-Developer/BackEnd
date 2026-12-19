package com.sudam.domain.push.service;

import com.sudam.domain.push.entity.PushToken;
import com.sudam.domain.push.repository.PushTokenRepository;
import com.sudam.domain.user.entity.User;
import com.sudam.domain.user.exception.UserException;
import com.sudam.domain.user.exception.code.UserErrorCode;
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
     *          같은 토큰으로 살아 있는 다른 계정 행은 해제한다.
     * @param userId 선생님 (= users.id)
     * @param token  FCM 등록 토큰
     * @throws UserException 회원이 없으면 USER404_1
     */
    @Transactional
    public void register(Long userId, String token) {
        LocalDateTime now = LocalDateTime.now(clock);
        // [알림 허용]이 연달아 와도 행이 둘 생기지 않도록 사용자 행으로 줄을 세운다. UNIQUE(user_id, token)는 마지막 안전망이다.
        User user = userRepository.findByIdForUpdate(userId)
                .orElseThrow(() -> new UserException(UserErrorCode.USER_NOT_FOUND));

        // FCM 토큰은 브라우저 단위라, 같은 브라우저에서 다른 계정으로 로그인해 등록하면 이전 계정의 알림이 이 기기로 오지 않게 한다.
        pushTokenRepository.findAllByTokenAndRevokedAtIsNull(token).stream()
                .filter(pushToken -> !userId.equals(pushToken.getUser().getId()))
                .forEach(pushToken -> pushToken.revoke(now));

        pushTokenRepository.findByUserIdAndToken(userId, token)
                .ifPresentOrElse(
                        pushToken -> pushToken.touch(now),
                        () -> pushTokenRepository.save(PushToken.create(user, token, now)));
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
