package com.sudam.domain.payment.entity;

import com.sudam.domain.payment.enums.SubscriptionState;
import com.sudam.domain.payment.enums.SubscriptionStatus;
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
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * 구독 (ERD 9 subscriptions, 1.2.2). 선생님당 1행. 첫 구독 결제 승인 때 생기고 이후 승인마다 결제일을 늘린다.
 * 화면 상태(이용 중 · 유예 · 만료)는 저장하지 않고 {@link #stateOn}으로 계산한다.
 */
@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Table(name = "subscriptions")
public class Subscription extends BaseTimeEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "teacher_id", nullable = false, unique = true)
    private TeacherProfile teacher;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private SubscriptionStatus status;

    // 시작일 = 첫 승인일. 만료 뒤 다시 입금해도 바꾸지 않는다.
    @Column(nullable = false)
    private LocalDate startedOn;

    @Column(nullable = false)
    private LocalDate nextBillingOn;

    // 문의로 해지한 시각 (P0에는 해지 버튼이 없다).
    private LocalDateTime endedAt;

    private Subscription(TeacherProfile teacher, LocalDate startedOn) {
        this.teacher = teacher;
        this.status = SubscriptionStatus.ACTIVE;
        this.startedOn = startedOn;
        this.nextBillingOn = startedOn.plusMonths(1);
    }

    /***
     * 함수 기능: 첫 구독 결제 승인으로 구독을 시작한다. 시작일 = 승인일, 다음 결제일 = 승인일 + 1개월.
     */
    public static Subscription start(TeacherProfile teacher, LocalDate approvedOn) {
        return new Subscription(teacher, approvedOn);
    }

    /***
     * 함수 기능: 이후 구독 결제 승인으로 다음 결제일을 늘린다 (ERD 9 '연장 규칙').
     *          결제일 전이나 유예 기간 안이면 결제일 + 1개월(미리 내면 쌓인다), 만료 뒤면 승인일 + 1개월.
     *          해지(ENDED)였다면 이용 중으로 되돌리고 만료 뒤 입금과 같이 승인일부터 센다. 시작일은 그대로 둔다.
     * @param graceDays 유예 일수 (설정값)
     */
    public void renew(LocalDate approvedOn, int graceDays) {
        if (status == SubscriptionStatus.ENDED || stateOn(approvedOn, graceDays) == SubscriptionState.EXPIRED) {
            this.status = SubscriptionStatus.ACTIVE;
            this.endedAt = null;
            this.nextBillingOn = approvedOn.plusMonths(1);
            return;
        }
        this.nextBillingOn = nextBillingOn.plusMonths(1);
    }

    /***
     * 함수 기능: 화면 상태를 계산한다. 오늘 < 결제일이면 이용 중, 결제일 + 유예 일수 전이면 유예, 그 뒤나 해지면 만료.
     */
    public SubscriptionState stateOn(LocalDate today, int graceDays) {
        if (status == SubscriptionStatus.ENDED) {
            return SubscriptionState.EXPIRED;
        }
        if (today.isBefore(nextBillingOn)) {
            return SubscriptionState.ACTIVE;
        }
        if (today.isBefore(nextBillingOn.plusDays(graceDays))) {
            return SubscriptionState.GRACE;
        }
        return SubscriptionState.EXPIRED;
    }
}
