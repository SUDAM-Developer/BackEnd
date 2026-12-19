package com.sudam.domain.report.repository;

import com.sudam.domain.report.entity.SettlementReport;
import com.sudam.domain.report.enums.ReportStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface SettlementReportRepository extends JpaRepository<SettlementReport, Long> {

    // 사이클의 리포트. 리포트를 만들 때 직전 사이클의 수행률을 가져오는 데 쓴다.
    Optional<SettlementReport> findByCycleId(Long cycleId);

    // 리포트가 이 상태인지. 학부모 교육비 링크가 함께 보낼 리포트를 보냈는지(SENT) 확인할 때 쓴다.
    boolean existsByIdAndStatus(Long id, ReportStatus status);

    // 리포트와 과외를 함께 조회한다. 조회 API가 선생님 확인 · 학생 이름에 과외를 쓰므로 한 쿼리로 가져온다.
    @Query("select r from SettlementReport r join fetch r.tutoring where r.id = :reportId")
    Optional<SettlementReport> findWithTutoringById(@Param("reportId") Long reportId);

    // 선생님의 삭제되지 않은 과외(종료 포함)에서 만든 리포트, 최근에 만든 순.
    // 목록에 학생 이름(과외)과 정산 월의 기준 시각(사이클 시작)을 쓰므로 둘 다 함께 가져온다.
    @Query("""
            select r from SettlementReport r join fetch r.tutoring t join fetch r.cycle
            where t.teacher.id = :teacherId
              and t.deletedAt is null
            order by r.id desc
            """)
    List<SettlementReport> findAllOfTeacher(@Param("teacherId") Long teacherId);

    // 선생님의 과외에서 발송 전(GENERATED) 상태의 리포트.
    @Query("""
            select count(r) from SettlementReport r
            where r.tutoring.teacher.id = :teacherId
              and r.tutoring.deletedAt is null
              and r.status = :status
            """)
    long countOfTeacherByStatus(@Param("teacherId") Long teacherId, @Param("status") ReportStatus status);

    // 삭제되지 않은 과외(종료 포함)에서 [from, to)에 만든 이 상태의 리포트. 리포트 미발송 재알림 스케줄러(#163)가 쓴다.
    @Query("""
            select r from SettlementReport r join fetch r.tutoring t
            where r.status = :status
              and r.createdAt >= :from and r.createdAt < :to
              and t.deletedAt is null
            """)
    List<SettlementReport> findCreatedBetween(@Param("status") ReportStatus status,
                                              @Param("from") LocalDateTime from,
                                              @Param("to") LocalDateTime to);

    // 코멘트 저장과 발송 확인이 동시에 들어와도 서로 덮어쓰지 않도록 리포트 행을 잠근다 (SELECT … FOR UPDATE).
    // 과외는 join fetch하지 않는다. 함께 잠그면 과외 행을 잠그는 정산 · 사이클 처리와 엉킬 수 있다.
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from SettlementReport r where r.id = :reportId")
    Optional<SettlementReport> findByIdForUpdate(@Param("reportId") Long reportId);

    // 회원 탈퇴: 선생님의 모든 과외 리포트에서 선생님 코멘트(학생 이야기)를 파기한다. AI 초안 원본 · 부드럽게 바꾼 문장도
    // 같은 이야기라 함께 비운다 (#156). 리포트 행은 청구(invoices.report_id)가 가리키고 있어 지우지 않는다.
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            update SettlementReport r set r.comment = null, r.aiDraftComment = null, r.aiSoftenedSentences = null
            where r.tutoring.id in (select t.id from Tutoring t where t.teacher.id = :teacherId)
            """)
    int clearCommentsByTeacherId(@Param("teacherId") Long teacherId);

    // 기록 수정이 발송 전 리포트를 다시 계산할 때 잠근다. 잠그지 않으면 전체 컬럼 UPDATE가 발송 확인 · AI 초안을 되돌린다.
    // findByIdForUpdate와 같은 이유로 과외는 join fetch하지 않는다.
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from SettlementReport r where r.cycle.id = :cycleId")
    Optional<SettlementReport> findByCycleIdForUpdate(@Param("cycleId") Long cycleId);
}
