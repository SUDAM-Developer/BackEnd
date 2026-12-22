package com.sudam.domain.push.repository;

import com.sudam.domain.push.entity.PushToken;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface PushTokenRepository extends JpaRepository<PushToken, Long> {

    Optional<PushToken> findByUserIdAndToken(Long userId, String token);

    // 발송 대상: 해제되지 않은 토큰
    List<PushToken> findAllByUserIdAndRevokedAtIsNull(Long userId);

    // 설정 '홈 화면 알림 상태': 해제되지 않은 토큰이 하나라도 있는지
    boolean existsByUserIdAndRevokedAtIsNull(Long userId);

    // 같은 기기 토큰으로 살아 있는 행 (다른 계정 행 해제용, idx_push_tokens_token)
    List<PushToken> findAllByTokenAndRevokedAtIsNull(String token);

    // 탈퇴하면 모든 기기의 push token을 지운다.
    @Modifying
    @Query("delete from PushToken p where p.user.id = :userId")
    void deleteAllByUserId(@Param("userId") Long userId);
}
