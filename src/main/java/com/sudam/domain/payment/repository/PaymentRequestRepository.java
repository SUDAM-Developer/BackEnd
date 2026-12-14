package com.sudam.domain.payment.repository;

import com.sudam.domain.payment.entity.PaymentRequest;
import com.sudam.domain.payment.enums.PaymentProduct;
import com.sudam.domain.payment.enums.PaymentRequestStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface PaymentRequestRepository extends JpaRepository<PaymentRequest, Long> {

    // 승인 · 반려는 이 잠금 안에서 상태를 확인하고 바꾼다 (중복 승인 방지, 11.5.4).
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from PaymentRequest p where p.id = :id")
    Optional<PaymentRequest> findByIdForUpdate(@Param("id") Long id);

    Optional<PaymentRequest> findByTeacherIdAndProductAndStatus(Long teacherId, PaymentProduct product,
                                                               PaymentRequestStatus status);

    // 가장 최근 요청 ('저장해 둔 과외' 카드의 확인 못 함 판단).
    Optional<PaymentRequest> findFirstByTeacherIdAndProductOrderByRequestedAtDescIdDesc(Long teacherId,
                                                                                       PaymentProduct product);

    List<PaymentRequest> findByTeacherIdAndStatus(Long teacherId, PaymentRequestStatus status);

    // 설정 '입금 내역' (1.2.5) 최신순.
    List<PaymentRequest> findByTeacherIdOrderByRequestedAtDescIdDesc(Long teacherId);

    // 관리자 목록 (11.5.4): 승인 대기 먼저 오래된 순, 처리된 요청은 최근 처리 순. 선생님 · 회원은 화면에 함께 보여 줘서 같이 읽는다.
    @Query(value = """
            select p from PaymentRequest p
            join fetch p.teacher t
            join fetch t.user
            where (:status is null or p.status = :status)
            order by case when p.status = com.sudam.domain.payment.enums.PaymentRequestStatus.PENDING then 0 else 1 end,
                     case when p.status = com.sudam.domain.payment.enums.PaymentRequestStatus.PENDING then p.requestedAt end asc,
                     p.processedAt desc, p.id desc
            """,
            countQuery = "select count(p) from PaymentRequest p where (:status is null or p.status = :status)")
    Page<PaymentRequest> findForAdmin(@Param("status") PaymentRequestStatus status, Pageable pageable);
}
