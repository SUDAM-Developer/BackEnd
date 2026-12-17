package com.sudam.domain.push.repository;

import com.sudam.domain.push.entity.PushToken;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface PushTokenRepository extends JpaRepository<PushToken, Long> {

    Optional<PushToken> findByUserIdAndToken(Long userId, String token);

    // 발송 대상: 해제되지 않은 토큰
    List<PushToken> findAllByUserIdAndRevokedAtIsNull(Long userId);
}
