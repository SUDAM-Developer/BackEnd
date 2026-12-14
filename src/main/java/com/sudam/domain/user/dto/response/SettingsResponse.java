package com.sudam.domain.user.dto.response;

import com.sudam.domain.payment.dto.response.CurriculumPassResponse;
import com.sudam.domain.payment.dto.response.PaymentSummary;
import com.sudam.domain.payment.enums.IntroState;
import com.sudam.domain.payment.enums.SubscriptionState;
import com.sudam.domain.user.entity.TeacherProfile;
import com.sudam.domain.user.enums.Provider;
import com.sudam.domain.user.enums.Subject;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

// profile · account · intro · curriculumPass · subscription은 DB 값이다.
// TODO: notification은 알림 도메인이 생기기 전까지 고정 기본값을 내려준다. intro의 '진단만 봄'은 소개서 작업에서 더한다.
public record SettingsResponse(
        Profile profile,
        Account account,
        Intro intro,
        CurriculumPass curriculumPass,
        Subscription subscription,
        Notification notification
) {

    // 내 정보 - 이름,과목
    public record Profile(String name, List<SubjectItem> subjects) {
    }

    public record SubjectItem(Subject code, String name) {
    }
    // 내 정보 - 로그인
    public record Account(Provider provider) {
    }
    // 결제, 이용권 - 소개서 전문
    public record Intro(IntroState status, LocalDateTime unlockedAt) {
    }
    // 결제, 이용권 - 커리큘럼 이용권
    public record CurriculumPass(int availableCount, LocalDateTime nearestExpiresAt, boolean hasPendingRequest,
                                 List<CurriculumPassResponse> items) {
    }
    // 결제, 이용권 - 구독
    public record Subscription(SubscriptionState status, LocalDate nextBillingOn, boolean hasPendingRequest) {
    }
    // 알림
    public record Notification(int sentCount, boolean pushEnabled) {
    }

    public static SettingsResponse from(TeacherProfile profile, Provider provider, PaymentSummary payment) {
        // OTHER는 enum 한글명("기타") 대신 선생님이 직접 입력한 과목명을 보여준다.
        List<SubjectItem> subjects = profile.getSubjects().stream()
                .map(subject -> new SubjectItem(subject,
                        subject == Subject.OTHER ? profile.getSubjectOther() : subject.getName()))
                .toList();

        return new SettingsResponse(
                new Profile(profile.getName(), subjects),
                new Account(provider),
                new Intro(payment.intro().status(), payment.intro().unlockedAt()),
                new CurriculumPass(payment.passes().availableCount(), payment.passes().nearestExpiresAt(),
                        payment.passes().hasPendingRequest(), payment.passes().items()),
                new Subscription(payment.subscription().status(), payment.subscription().nextBillingOn(),
                        payment.subscription().hasPendingRequest()),
                new Notification(0, false)
        );
    }
}
