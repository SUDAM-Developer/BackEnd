package com.sudam.domain.makeup.repository;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import com.sudam.domain.makeup.entity.MakeupRequest;
import com.sudam.domain.makeup.enums.MakeupRequestStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface MakeupRequestRepository extends JpaRepository<MakeupRequest, Long> {

    boolean existsByCanceledSessionId(Long canceledSessionId);

    // 선생님 [다시 보내기]와 학부모 답변이 겹쳐도 서로 덮어쓰지 않도록 요청 행만 잠근다 (SELECT … FOR UPDATE).
    // 회차 · 과외는 join fetch하지 않는다. 함께 잠그면 과외 행을 잠그는 정산 · 일정 처리와 엉킬 수 있다.
    // 잠근 뒤 findWithTutoringById로 연관을 읽는다 (같은 인스턴스라 잠근 시점의 값이다).
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select m from MakeupRequest m where m.id = :id")
    Optional<MakeupRequest> findByIdForUpdate(@Param("id") Long id);

    @Query("""
            select m from MakeupRequest m
            join fetch m.canceledSession s
            join fetch s.tutoring
            where m.id = :makeupRequestId
            """)
    Optional<MakeupRequest> findWithTutoringById(@Param("makeupRequestId") Long makeupRequestId);

    // 과외의 보강 요청 중 이 상태들인 것 (최신 순). 확정된 요청은 보강 회차를 함께 가져온다. 학생 상세 일정 카드에 쓴다.
    @Query("""
            select m from MakeupRequest m
            left join fetch m.makeupSession
            where m.canceledSession.tutoring.id = :tutoringId and m.status in :statuses
            order by m.id desc
            """)
    List<MakeupRequest> findOpenByTutoringId(@Param("tutoringId") Long tutoringId,
                                             @Param("statuses") Collection<MakeupRequestStatus> statuses);

    // 선생님의 선택 대기 · 다른 날짜 요청 보강 요청 (삭제된 과외 제외). 홈 '보강 답변 확인'에 쓴다.
    // 휴강 회차를 함께 가져와 과외 ID를 추가 쿼리 없이 꺼낸다.
    @Query("""
            select m from MakeupRequest m
            join fetch m.canceledSession s
            where s.tutoring.teacher.id = :teacherId
              and s.tutoring.deletedAt is null
              and m.status in (com.sudam.domain.makeup.enums.MakeupRequestStatus.SENT,
                               com.sudam.domain.makeup.enums.MakeupRequestStatus.OTHER_DATE_REQUESTED)
            """)
    List<MakeupRequest> findOpenOfTeacher(@Param("teacherId") Long teacherId);

    // 휴강 회차들에 걸린 보강 요청 (휴강 1건당 최대 1건). 확정된 요청은 보강 회차를 함께 가져온다. 일정 daily 휴강 카드에 쓴다.
    @Query("""
            select m from MakeupRequest m
            left join fetch m.makeupSession
            where m.canceledSession.id in :canceledSessionIds
            """)
    List<MakeupRequest> findAllByCanceledSessionIdIn(
            @Param("canceledSessionIds") Collection<Long> canceledSessionIds);

    // 지울 보강 회차를 가진 보강 요청 (학부모가 날짜를 고른 SELECTED). 수업 종료 때 회차보다 먼저 지운다.
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("delete from MakeupRequest m where m.makeupSession.id in :sessionIds")
    int deleteAllByMakeupSessionIdIn(@Param("sessionIds") Collection<Long> sessionIds);
}
