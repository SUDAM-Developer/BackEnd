package com.sudam.domain.makeup.repository;

import com.sudam.domain.makeup.entity.MakeupRequest;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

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
}
