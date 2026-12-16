package com.sudam.domain.payment.entity;

import com.sudam.domain.payment.enums.CurriculumPassState;
import com.sudam.domain.payment.exception.PaymentException;
import com.sudam.domain.payment.exception.code.PaymentErrorCode;
import com.sudam.domain.user.entity.TeacherProfile;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.LocalDateTime;

/**
 * 커리큘럼 이용권 (ERD 9 curriculum_passes, 11.5.3). 묶음 또는 이용권 결제 승인 1건당 1개.
 * 기한은 승인 시각 + 1개월, 사용 전 · 만료 전에 1회만 1개월 연장한다. 상태는 저장하지 않고 계산한다.
 */
@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Table(name = "curriculum_passes")
public class CurriculumPass {

    private static final int MAX_EXTENSIONS = 1;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "teacher_id", nullable = false)
    private TeacherProfile teacher;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "payment_request_id", nullable = false, unique = true)
    private PaymentRequest paymentRequest;

    @Column(nullable = false)
    private LocalDateTime expiresAt;

    @JdbcTypeCode(SqlTypes.TINYINT)
    @Column(nullable = false)
    private Integer extensionCount;

    private LocalDateTime extendedAt;

    // 커리큘럼 생성이 성공한 시각. 값이 있으면 '사용함'.
    private LocalDateTime usedAt;

    // '사용함 · 학생 이름' 표시용 스냅샷.
    @Column(length = 10)
    private String usedStudentName;

    // updated_at이 없는 테이블이라 BaseTimeEntity를 쓰지 않고 지급 시각을 직접 넣는다.
    @Column(nullable = false, updatable = false)
    private LocalDateTime createdAt;

    private CurriculumPass(TeacherProfile teacher, PaymentRequest paymentRequest, LocalDateTime grantedAt) {
        this.teacher = teacher;
        this.paymentRequest = paymentRequest;
        this.expiresAt = grantedAt.plusMonths(1);
        this.extensionCount = 0;
        this.createdAt = grantedAt;
    }

    /***
     * 함수 기능: 결제 승인으로 이용권 1개를 지급한다. 기한은 승인 시각 + 1개월.
     */
    public static CurriculumPass grant(PaymentRequest paymentRequest, LocalDateTime grantedAt) {
        return new CurriculumPass(paymentRequest.getTeacher(), paymentRequest, grantedAt);
    }

    public CurriculumPassState stateAt(LocalDateTime now) {
        if (usedAt != null) {
            return CurriculumPassState.USED;
        }
        return expiresAt.isAfter(now) ? CurriculumPassState.AVAILABLE : CurriculumPassState.EXPIRED;
    }

    public boolean isExtended() {
        return extensionCount > 0;
    }

    // 연장 버튼 표시 조건 (1.2.5): 사용 가능하고 아직 연장하지 않았을 때.
    public boolean isExtendableAt(LocalDateTime now) {
        return stateAt(now) == CurriculumPassState.AVAILABLE && extensionCount < MAX_EXTENSIONS;
    }

    /***
     * 함수 기능: 기한을 1개월 늘린다 (1.2.5). 사용함 · 만료 · 이미 연장이면 PAYMENT409_3.
     */
    public void extend(LocalDateTime now) {
        if (!isExtendableAt(now)) {
            throw new PaymentException(PaymentErrorCode.PASS_NOT_EXTENDABLE);
        }
        this.expiresAt = expiresAt.plusMonths(1);
        this.extensionCount = extensionCount + 1;
        this.extendedAt = now;
    }

    /***
     * 함수 기능: 커리큘럼 생성이 성공한 트랜잭션에서 '사용함'으로 바꾼다 (11.5.3). 실패하면 부르지 않으므로 차감되지 않는다.
     * @param now 사용 시각
     * @param studentName '사용함 · 학생 이름' 표시용 스냅샷 (10자)
     * @throws PaymentException 이미 사용했거나 만료된 이용권 (PAYMENT409_4)
     */
    public void use(LocalDateTime now, String studentName) {
        if (stateAt(now) != CurriculumPassState.AVAILABLE) {
            throw new PaymentException(PaymentErrorCode.PASS_NOT_USABLE);
        }
        this.usedAt = now;
        this.usedStudentName = studentName;
    }
}
