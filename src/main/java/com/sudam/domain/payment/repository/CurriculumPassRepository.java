package com.sudam.domain.payment.repository;

import com.sudam.domain.payment.entity.CurriculumPass;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface CurriculumPassRepository extends JpaRepository<CurriculumPass, Long> {

    // 설정 '결제 · 이용권' 목록. 만료가 가까운 것부터 (11.5.3 사용 순서와 같다).
    List<CurriculumPass> findByTeacherIdOrderByExpiresAtAscIdAsc(Long teacherId);
}
