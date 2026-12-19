package com.sudam.domain.report.repository;

import com.sudam.domain.report.entity.SettlementReportProgress;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface SettlementReportProgressRepository extends JpaRepository<SettlementReportProgress, Long> {

    // 리포트의 진도 표를 표시 순서대로 가져온다.
    List<SettlementReportProgress> findAllByReportIdOrderBySortOrder(Long reportId);

    // 리포트의 진도 표를 지운다. 재계산이 진도 표를 다시 만들 때 쓴다.
    // Hibernate는 flush 때 INSERT를 DELETE보다 먼저 보내 같은 교재 행이 유니크 제약에 걸리므로, 벌크 DELETE로 바로 지운다.
    @Modifying
    @Query("delete from SettlementReportProgress p where p.report.id = :reportId")
    void deleteAllByReportId(@Param("reportId") Long reportId);
}
