package com.sudam.domain.payment.entity;

import com.sudam.domain.payment.enums.PaymentProduct;
import com.sudam.domain.payment.enums.PaymentRequestStatus;
import com.sudam.domain.payment.exception.PaymentException;
import com.sudam.domain.payment.exception.code.PaymentErrorCode;
import com.sudam.domain.user.entity.TeacherProfile;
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
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * 결제 요청 (ERD 9 payment_requests). 선생님이 [입금했어요]를 누르면 PENDING으로 생기고,
 * 운영자가 통장을 확인해 승인 · 반려한다. 승인 전에는 아무것도 열리지 않는다.
 *
 * <p>'같은 상품 승인 대기는 선생님당 1건'은 생성 열 pending_key + UNIQUE(teacher_id, pending_key)로 DB가 보장한다.
 * pending_key는 DB가 계산하는 열이라 엔티티에 매핑하지 않는다.
 */
@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Table(name = "payment_requests")
public class PaymentRequest extends BaseTimeEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "teacher_id", nullable = false)
    private TeacherProfile teacher;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private PaymentProduct product;

    // 요청 시점 가격 스냅샷. 설정값이 바뀌어도 이 요청의 금액은 그대로다.
    @Column(nullable = false)
    private Integer amount;

    // 입금자명 = 요청 시점 선생님 프로필 이름 (11.5.1).
    @Column(nullable = false, length = 10)
    private String depositorName;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private PaymentRequestStatus status;

    // 구독 요청 때 저장한 과외 (1.2.2). 과외 도메인 엔티티에 묶이지 않게 ID만 둔다. 탈퇴로 저장본이 지워지면 DB가 NULL로 바꾼다.
    private Long tutoringDraftId;

    // 커리큘럼 진입(11.3.1)에서 온 결제의 상담 학생. 승인 후 [커리큘럼 받기]가 이 학생으로 바로 만든다. 탈퇴로 지워지면 DB가 NULL로 바꾼다.
    private Long consultStudentId;

    @Column(nullable = false)
    private LocalDateTime requestedAt;

    private LocalDateTime processedAt;

    // 승인 · 반려한 운영자 (users.is_admin).
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "processed_by")
    private User processedBy;

    @Column(length = 200)
    private String rejectReason;

    // 24시간 넘은 승인 대기 관리자 알림 1회 (11.5.4). 알림 방식이 정해지면 채운다.
    private LocalDateTime adminAlertedAt;

    private PaymentRequest(TeacherProfile teacher, PaymentProduct product, int amount, String depositorName,
                           LocalDateTime requestedAt) {
        this.teacher = teacher;
        this.product = product;
        this.amount = amount;
        this.depositorName = depositorName;
        this.status = PaymentRequestStatus.PENDING;
        this.requestedAt = requestedAt;
    }

    /***
     * 함수 기능: [입금했어요]로 승인 대기 결제 요청을 만든다.
     * @param amount 요청 시점 가격
     * @param depositorName 선생님 프로필 이름
     */
    public static PaymentRequest request(TeacherProfile teacher, PaymentProduct product, int amount,
                                         String depositorName, LocalDateTime requestedAt) {
        return new PaymentRequest(teacher, product, amount, depositorName, requestedAt);
    }

    /***
     * 함수 기능: 과외 임시 저장과 함께 만든 구독 결제 요청이면 저장본을 연결한다.
     */
    public void linkTutoringDraft(Long tutoringDraftId) {
        this.tutoringDraftId = tutoringDraftId;
    }

    /***
     * 함수 기능: [커리큘럼 초안 받기]에서 온 결제면 상담 학생을 연결한다 (승인 후 [커리큘럼 받기]용).
     */
    public void linkConsultStudent(Long consultStudentId) {
        this.consultStudentId = consultStudentId;
    }

    /***
     * 함수 기능: 승인한다. 승인 대기일 때만 바뀌고, 이미 처리했으면 PAYMENT409_1 (중복 승인 방지).
     */
    public void approve(User admin, LocalDateTime at) {
        ensurePending();
        this.status = PaymentRequestStatus.APPROVED;
        this.processedBy = admin;
        this.processedAt = at;
    }

    /***
     * 함수 기능: 반려('확인 못 함')한다. 승인 대기일 때만 바뀐다.
     * @param reason 반려 사유 (선택, 빈 문자열이면 null)
     */
    public void reject(User admin, LocalDateTime at, String reason) {
        ensurePending();
        this.status = PaymentRequestStatus.REJECTED;
        this.processedBy = admin;
        this.processedAt = at;
        this.rejectReason = (reason == null || reason.isBlank()) ? null : reason.strip();
    }

    public boolean isPending() {
        return status == PaymentRequestStatus.PENDING;
    }

    private void ensurePending() {
        if (!isPending()) {
            throw new PaymentException(PaymentErrorCode.ALREADY_PROCESSED);
        }
    }
}
