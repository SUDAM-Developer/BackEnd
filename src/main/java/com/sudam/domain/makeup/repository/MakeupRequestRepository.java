package com.sudam.domain.makeup.repository;

import com.sudam.domain.makeup.entity.MakeupRequest;
import org.springframework.data.jpa.repository.JpaRepository;

public interface MakeupRequestRepository extends JpaRepository<MakeupRequest, Long> {

    boolean existsByCanceledSessionId(Long canceledSessionId);
}
