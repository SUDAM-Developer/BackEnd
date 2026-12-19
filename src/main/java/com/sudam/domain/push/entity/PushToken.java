package com.sudam.domain.push.entity;

import com.sudam.domain.push.enums.PushPlatform;
import com.sudam.domain.user.entity.User;
import com.sudam.global.entity.BaseTimeEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * 선생님 웹 푸시 토큰 (ERD push_tokens). 기기마다 1행이고, 해제해도 행은 지우지 않고 revoked_at만 채운다.
 */
@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Table(
        name = "push_tokens",
        uniqueConstraints = @UniqueConstraint(name = "uk_push_tokens_user_id_token", columnNames = {"user_id", "token"})
)
public class PushToken extends BaseTimeEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @Column(nullable = false, length = 255)
    private String token;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private PushPlatform platform;

    // 마지막으로 등록한 시각. 같은 토큰을 다시 등록하면 갱신한다.
    @Column(nullable = false)
    private LocalDateTime lastSeenAt;

    private LocalDateTime revokedAt;

    public static PushToken create(User user, String token, LocalDateTime at) {
        PushToken pushToken = new PushToken();
        pushToken.user = user;
        pushToken.token = token;
        pushToken.platform = PushPlatform.WEB;
        pushToken.lastSeenAt = at;
        return pushToken;
    }

    /***
     * 함수 기능: 같은 토큰을 다시 등록했을 때 등록 시각을 갱신한다. 해제했던 토큰이면 다시 켠다.
     * @param at 등록 시각
     */
    public void touch(LocalDateTime at) {
        this.lastSeenAt = at;
        this.revokedAt = null;
    }

    public void revoke(LocalDateTime at) {
        this.revokedAt = at;
    }
}
