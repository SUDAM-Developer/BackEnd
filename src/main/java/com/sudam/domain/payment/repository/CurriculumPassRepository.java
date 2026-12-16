package com.sudam.domain.payment.repository;

import com.sudam.domain.payment.entity.CurriculumPass;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDateTime;

import java.util.List;
import java.util.Optional;

public interface CurriculumPassRepository extends JpaRepository<CurriculumPass, Long> {

    // 설정 '결제 · 이용권' 목록. 만료가 가까운 것부터 (11.5.3 사용 순서와 같다).
    List<CurriculumPass> findByTeacherIdOrderByExpiresAtAscIdAsc(Long teacherId);

    // 쓸 수 있는 이용권(미사용 · 만료 전)이 있는지 (커리큘럼 초안 받기 전 확인, 11.3.1).
    boolean existsByTeacherIdAndUsedAtIsNullAndExpiresAtAfter(Long teacherId, LocalDateTime now);

    // 쓸 이용권: 만료가 가장 가까운 것부터 (11.5.3). 부르는 쪽이 프로필 행을 먼저 잠가 같은 선생님의 사용을 한 줄로 세운다.
    Optional<CurriculumPass> findFirstByTeacherIdAndUsedAtIsNullAndExpiresAtAfterOrderByExpiresAtAscIdAsc(
            Long teacherId, LocalDateTime now);
}
