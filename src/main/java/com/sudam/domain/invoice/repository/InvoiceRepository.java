package com.sudam.domain.invoice.repository;

import com.sudam.domain.invoice.entity.Invoice;
import com.sudam.domain.invoice.enums.InvoiceStatus;
import com.sudam.domain.report.enums.ReportStatus;
import com.sudam.domain.tutoring.enums.TutoringStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface InvoiceRepository extends JpaRepository<Invoice, Long> {

    // 입금 반영 · 확인 요청 · 금액 수정이 동시에 들어와도 합계와 상태가 어긋나지 않도록 청구 행을 잠근다 (SELECT … FOR UPDATE).
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select i from Invoice i where i.id = :id")
    Optional<Invoice> findByIdForUpdate(@Param("id") Long id);

    // 정산 리포트에 붙은 취소 안 된 청구. 리포트는 청구 ID를 갖지 않으므로 청구의 report_id로 찾는다.
    // 선생님 확인(과외 소유 · 삭제 여부)을 같은 쿼리에서 해서 남의 리포트도 '없음'으로 보이게 하고, 과외는 함께 가져온다.
    @Query("""
            select i from Invoice i join fetch i.tutoring t
            where i.reportId = :reportId
              and t.teacher.id = :teacherId
              and t.deletedAt is null
              and i.status <> com.sudam.domain.invoice.enums.InvoiceStatus.CANCELED
            """)
    Optional<Invoice> findActiveByReportIdAndTeacherId(@Param("reportId") Long reportId,
                                                       @Param("teacherId") Long teacherId);

    // 리포트 발송 확인 때 안내 시각을 남길 청구. 입금 반영과 겹쳐도 상태를 덮어쓰지 않도록 청구 행을 잠근다.
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            select i from Invoice i
            where i.reportId = :reportId
              and i.status <> com.sudam.domain.invoice.enums.InvoiceStatus.CANCELED
            """)
    Optional<Invoice> findActiveByReportIdForUpdate(@Param("reportId") Long reportId);

    // 수입 탭 '그 달' 청구: 선생님의 삭제되지 않은 과외(종료 포함)에서 안내일(notified_at, 없으면 created_at)이 [start, end)인 취소 안 된 청구.
    // 과외는 학생 이름 때문에 함께 가져오고, 입금 목록은 default_batch_fetch_size로 한 번에 모아 온다.
    @Query("""
            select i from Invoice i join fetch i.tutoring t
            where t.teacher.id = :teacherId
              and t.deletedAt is null
              and i.status <> com.sudam.domain.invoice.enums.InvoiceStatus.CANCELED
              and coalesce(i.notifiedAt, i.createdAt) >= :start
              and coalesce(i.notifiedAt, i.createdAt) < :end
            """)
    List<Invoice> findAllOfTeacherAnnouncedBetween(@Param("teacherId") Long teacherId,
                                                   @Param("start") LocalDateTime start,
                                                   @Param("end") LocalDateTime end);

    // 선생님의 삭제되지 않은 과외에서 주어진 상태의 청구 (안내일과 관계없이). 이전 달 잔액 · 앞선 청구 잔액 계산에 쓴다.
    @Query("""
            select i from Invoice i join fetch i.tutoring t
            where t.teacher.id = :teacherId
              and t.deletedAt is null
              and i.status in :statuses
            """)
    List<Invoice> findAllOfTeacherByStatusIn(@Param("teacherId") Long teacherId,
                                             @Param("statuses") Collection<InvoiceStatus> statuses);

    // 한 과외에서 주어진 상태의 청구. 입금 확인 후 그 과외의 앞선 청구 잔액을 다시 계산할 때 쓴다.
    @Query("""
            select i from Invoice i
            where i.tutoring.id = :tutoringId
              and i.status in :statuses
            """)
    List<Invoice> findAllByTutoringIdAndStatusIn(@Param("tutoringId") Long tutoringId,
                                                 @Param("statuses") Collection<InvoiceStatus> statuses);

    // 선생님 미입금 알림(#163) 대상: 알림을 켠 수업 중 과외의 아직 안 보낸 입금 대기 청구 중 학부모에게 보이는 것
    // (리포트 없는 청구이거나 리포트를 보낸 청구, 학부모 교육비 링크와 같은 기준). 과외를 함께 가져온다.
    @Query("""
            select i from Invoice i join fetch i.tutoring t
            where i.status = :status
              and i.reminderSentAt is null
              and t.status = :tutoringStatus
              and t.deletedAt is null
              and exists (select s from TutoringSetting s where s.tutoring = t and s.unpaidReminderEnabled = true)
              and (i.reportId is null
                   or exists (select r from SettlementReport r where r.id = i.reportId and r.status = :sentStatus))
            """)
    List<Invoice> findUnpaidReminderTargets(@Param("status") InvoiceStatus status,
                                            @Param("tutoringStatus") TutoringStatus tutoringStatus,
                                            @Param("sentStatus") ReportStatus sentStatus);

    // 사이클을 청구한 청구 중 취소되지 않은 최신 것 (선불 이번 사이클 청구: FIRST 또는 NEXT). 수업 종료에 쓴다.
    Optional<Invoice> findFirstByBilledCycleIdAndStatusNotOrderByIdDesc(Long billedCycleId, InvoiceStatus status);
}
