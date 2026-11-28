package com.sudam.domain.tutoring.repository;

import com.sudam.domain.tutoring.entity.TutoringPolicy;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface TutoringPolicyRepository extends JpaRepository<TutoringPolicy, Long> {

    // 사이클별 적용 정책은 이 목록을 TutoringPolicies.applicableTo에 넘겨 고른다.
    @Query("""
            select p from TutoringPolicy p
            where p.tutoring.id = :tutoringId
            order by p.effectiveCycleNo, p.id
            """)
    List<TutoringPolicy> findAllByTutoringId(@Param("tutoringId") Long tutoringId);

    // 과외의 최신 정책 (적용 회차가 가장 크고, 같으면 나중에 만든 것). findAllByTutoringId 정렬의 마지막 행과 같다.
    Optional<TutoringPolicy> findTopByTutoringIdOrderByEffectiveCycleNoDescIdDesc(Long tutoringId);

    // 여러 과외의 정책 이력을 한 번에 (예정 회차 사이클 예측). 과외별로 묶어 TutoringPolicies.applicableTo에 넘긴다.
    List<TutoringPolicy> findAllByTutoringIdIn(Collection<Long> tutoringIds);
}
