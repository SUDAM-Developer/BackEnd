package com.sudam.domain.payment.dto.response;

import com.sudam.domain.payment.enums.IntroState;
import com.sudam.domain.payment.enums.SubscriptionState;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 설정 '결제 · 이용권' 카드(1.2.5)에 쓰는 선생님의 결제 상태 묶음. 설정 조회(GET /users/me/settings)가 그대로 옮겨 담는다.
 */
public record PaymentSummary(Intro intro, Passes passes, Subscription subscription) {

    /**
     * @param status     UNLOCKED · PENDING · NONE
     * @param unlockedAt 소개서 전문이 열린 시각
     */
    public record Intro(IntroState status, LocalDateTime unlockedAt) {
    }

    /**
     * @param availableCount    사용 가능한 이용권 수
     * @param nearestExpiresAt  사용 가능한 것 중 가장 이른 만료 시각
     * @param hasPendingRequest 묶음 또는 이용권 결제가 승인 대기 중인지
     * @param items             이용권 전체 (만료가 가까운 순)
     */
    public record Passes(int availableCount, LocalDateTime nearestExpiresAt, boolean hasPendingRequest,
                         List<CurriculumPassResponse> items) {
    }

    /**
     * @param status            NONE · ACTIVE · GRACE · EXPIRED
     * @param nextBillingOn     다음 결제일. 구독이 없으면 null
     * @param hasPendingRequest 구독 결제가 승인 대기 중인지
     */
    public record Subscription(SubscriptionState status, LocalDate nextBillingOn, boolean hasPendingRequest) {
    }
}
