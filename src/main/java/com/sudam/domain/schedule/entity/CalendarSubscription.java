package com.sudam.domain.schedule.entity;

import com.sudam.domain.participant.entity.Participant;
import com.sudam.domain.schedule.enums.CalendarOwnerType;
import com.sudam.domain.user.entity.TeacherProfile;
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
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * 캘린더 구독 (ERD calendar_subscriptions). 추측할 수 없는 토큰으로 ICS 피드를 연다.
 *
 * <p>'주인마다 살아 있는 토큰은 1개'는 생성 열 active_key + UNIQUE로 DB가 보장한다. active_key는 DB가 계산하는 열이라
 * 엔티티에 매핑하지 않는다. 재발급하면 이전 토큰을 폐기(revoked_at)하고 새 행을 만든다.
 */
@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Table(name = "calendar_subscriptions")
public class CalendarSubscription extends BaseTimeEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private CalendarOwnerType ownerType;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "teacher_id")
    private TeacherProfile teacher;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "participant_id")
    private Participant participant;

    @Column(nullable = false, length = 64, unique = true)
    private String token;

    @Column(nullable = false)
    private LocalDateTime issuedAt;

    private LocalDateTime revokedAt;

    // 캘린더 앱이 마지막으로 가져간 시각 (운영 확인용).
    private LocalDateTime lastFetchedAt;

    public static CalendarSubscription forTeacher(TeacherProfile teacher, String token, LocalDateTime issuedAt) {
        CalendarSubscription subscription = new CalendarSubscription();
        subscription.ownerType = CalendarOwnerType.TEACHER;
        subscription.teacher = teacher;
        subscription.token = token;
        subscription.issuedAt = issuedAt;
        return subscription;
    }

    public static CalendarSubscription forParticipant(Participant participant, String token, LocalDateTime issuedAt) {
        CalendarSubscription subscription = new CalendarSubscription();
        subscription.ownerType = CalendarOwnerType.PARTICIPANT;
        subscription.participant = participant;
        subscription.token = token;
        subscription.issuedAt = issuedAt;
        return subscription;
    }

    public void revoke(LocalDateTime at) {
        this.revokedAt = at;
    }

    public void markFetched(LocalDateTime at) {
        this.lastFetchedAt = at;
    }

    public boolean isRevoked() {
        return revokedAt != null;
    }
}
