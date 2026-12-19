package com.sudam.domain.user.dto.response;

import com.sudam.domain.payment.dto.response.CurriculumPassResponse;
import com.sudam.domain.payment.dto.response.PaymentSummary;
import com.sudam.domain.payment.enums.IntroState;
import com.sudam.domain.payment.enums.SubscriptionState;
import com.sudam.domain.user.entity.TeacherProfile;
import com.sudam.domain.user.enums.Provider;
import com.sudam.domain.user.enums.Subject;
import lombok.Builder;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

// 설정 화면(T-18) 조회 응답
@Builder
public record SettingsResponse(
        Profile profile, // 내 정보 - 이름 · 과목
        Account account, // 내 정보 - 로그인 수단
        Intro intro, // 결제 · 이용권 - 소개서 전문
        CurriculumPass curriculumPass, // 결제 · 이용권 - 커리큘럼 이용권
        Subscription subscription, // 결제 · 이용권 - 구독
        Notification notification // 알림 - 발송 기록 건수 · 홈 화면 알림 상태
) {

    @Builder
    public record Profile(
            String name, // 선생님 이름
            List<SubjectItem> subjects // 가르치는 과목 목록
    ) {
    }

    @Builder
    public record SubjectItem(
            Subject code, // 과목 코드
            String name // 화면에 보일 과목명. OTHER면 선생님이 직접 입력한 과목명
    ) {
    }

    @Builder
    public record Account(
            Provider provider // 로그인 수단 (KAKAO)
    ) {
    }

    @Builder
    public record Intro(
            IntroState status, // UNLOCKED 전문 열림 · PENDING 승인 대기 · DIAGNOSED 무료 진단만 봄 · NONE 없음
            LocalDateTime unlockedAt // 전문이 열린 시각. 열리지 않았으면 null
    ) {
    }

    @Builder
    public record CurriculumPass(
            int availableCount, // 사용 가능한 이용권 수
            LocalDateTime nearestExpiresAt, // 사용 가능한 이용권 중 가장 이른 만료 시각. 없으면 null
            boolean hasPendingRequest, // 묶음 · 이용권 결제 승인 대기 여부
            List<CurriculumPassResponse> items // 이용권 전체 (만료가 가까운 순)
    ) {
    }

    @Builder
    public record Subscription(
            SubscriptionState status, // 구독 상태
            LocalDate nextBillingOn, // 다음 결제일. 구독이 없으면 null
            boolean hasPendingRequest // 구독 결제 승인 대기 여부
    ) {
    }

    @Builder
    public record Notification(
            int sentCount, // 발송 기록 건수: 보냄 · 확인함 탭에 보이는 공유 (SENT · VIEWED)
            boolean pushEnabled // 홈 화면 알림 상태: 해제되지 않은 푸시 토큰이 하나라도 있으면 true
    ) {
    }

    public static SettingsResponse from(TeacherProfile profile, Provider provider, PaymentSummary payment,
                                        Notification notification) {
        // OTHER는 enum 한글명("기타") 대신 선생님이 직접 입력한 과목명을 보여준다.
        List<SubjectItem> subjects = profile.getSubjects().stream()
                .map(subject -> SubjectItem.builder()
                        .code(subject)
                        .name(subject == Subject.OTHER ? profile.getSubjectOther() : subject.getName())
                        .build())
                .toList();

        return SettingsResponse.builder()
                .profile(Profile.builder()
                        .name(profile.getName())
                        .subjects(subjects)
                        .build())
                .account(Account.builder()
                        .provider(provider)
                        .build())
                .intro(Intro.builder()
                        .status(payment.intro().status())
                        .unlockedAt(payment.intro().unlockedAt())
                        .build())
                .curriculumPass(CurriculumPass.builder()
                        .availableCount(payment.passes().availableCount())
                        .nearestExpiresAt(payment.passes().nearestExpiresAt())
                        .hasPendingRequest(payment.passes().hasPendingRequest())
                        .items(payment.passes().items())
                        .build())
                .subscription(Subscription.builder()
                        .status(payment.subscription().status())
                        .nextBillingOn(payment.subscription().nextBillingOn())
                        .hasPendingRequest(payment.subscription().hasPendingRequest())
                        .build())
                .notification(notification)
                .build();
    }
}
