package com.sudam.domain.makeup.repository;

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
}
