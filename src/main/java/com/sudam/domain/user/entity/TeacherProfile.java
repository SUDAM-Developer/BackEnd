package com.sudam.domain.user.entity;

import com.sudam.domain.user.enums.OnboardingStage;
import com.sudam.domain.user.enums.Subject;
import com.sudam.global.entity.BaseTimeEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.MapsId;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.EnumSet;
import java.util.Set;

@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Table(name = "teacher_profiles")
public class TeacherProfile extends BaseTimeEntity {

    // PK = users.id. 회원당 프로필 1개.
    @Id
    private Long id;

    @MapsId
    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id")
    private User user;

    // 선생님 이름
    @Column(nullable = false, length = 10)
    private String name;

    // subjects에 OTHER가 있을 때만 값이 있다. 과외의 subject_other와는 별개 값이다.
    @Column(length = 20)
    private String subjectOther;

    // 과목은 별도 테이블 없이 JSON 배열(["ENGLISH","MATH"])로 한 컬럼에 저장한다.
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(nullable = false)
    private Set<Subject> subjects;

    // 가입 마지막 단계 (1.1.5). NULL이면 아직 고르지 않았다(가입 중).
    @Enumerated(EnumType.STRING)
    @Column(length = 10)
    private OnboardingStage onboardingStage;

    // 처음 과외를 만든 시각. 탭 잠금 해제 기준이라 과외를 모두 종료 · 삭제해도 지우지 않는다.
    @Column(name = "first_tutoring_created_at")
    private LocalDateTime firstTutoringCreatedAt;

    // 소개서 전문 열림 = 묶음 결제 승인 시각 (11.5.4). NULL이면 진단 · 미리보기만 볼 수 있다.
    private LocalDateTime introUnlockedAt;

    // 첫 과외 준비 카드 ✕ 시각 (11.1.1). 네 단계를 마친 뒤에만 숨길 수 있다.
    private LocalDateTime prepCardHiddenAt;

    private TeacherProfile(User user, String name, Collection<Subject> subjects, String subjectOther) {
        this.user = user;
        update(name, subjects, subjectOther);
    }

    public static TeacherProfile create(User user, String name, Collection<Subject> subjects, String subjectOther) {
        return new TeacherProfile(user, name, subjects, subjectOther);
    }

    /***
     * 함수 기능: 이름·과목·기타 과목명을 전체 교체한다 (PUT 의미).
     * @param subjectOther OTHER가 없으면 호출자가 null로 정규화해서 넘긴다
     */
    public void update(String name, Collection<Subject> subjects, String subjectOther) {
        this.name = name;
        this.subjects = EnumSet.copyOf(subjects);
        this.subjectOther = subjectOther;
    }

    /***
     * 함수 기능: 첫 과외 생성 시각을 비어 있을 때만 기록한다.
     * @return 이번 호출로 처음 기록했으면 true, 이미 값이 있어 그대로 두었으면 false
     */
    public boolean markFirstTutoringCreated(LocalDateTime at) {
        if (this.firstTutoringCreatedAt != null) {
            return false;
        }
        this.firstTutoringCreatedAt = at;
        return true;
    }

    /***
     * 함수 기능: 묶음 결제 승인으로 소개서 전문을 연다 (11.5.4). 이미 열려 있으면 처음 연 시각을 그대로 둔다.
     */
    public void unlockIntro(LocalDateTime at) {
        if (this.introUnlockedAt == null) {
            this.introUnlockedAt = at;
        }
    }

    public boolean isIntroUnlocked() {
        return introUnlockedAt != null;
    }

    /***
     * 함수 기능: 가입 마지막 단계를 고른다 (1.1.5). 다시 고르면 덮어쓴다.
     */
    public void chooseStage(OnboardingStage stage) {
        this.onboardingStage = stage;
    }

    /***
     * 함수 기능: 준비 중 홈 + 탭 잠금인지 (11.1.2). '첫 과외 준비'를 골랐고 과외를 한 번도 만들지 않았을 때다.
     *          과외를 만든 뒤 모두 종료 · 삭제해도 다시 잠그지 않는다 (first_tutoring_created_at은 지우지 않는다).
     */
    public boolean isTabsLocked() {
        return onboardingStage == OnboardingStage.PREPARING && firstTutoringCreatedAt == null;
    }

    public void hidePrepCard(LocalDateTime at) {
        if (this.prepCardHiddenAt == null) {
            this.prepCardHiddenAt = at;
        }
    }

    public boolean isPrepCardHidden() {
        return prepCardHiddenAt != null;
    }
}
