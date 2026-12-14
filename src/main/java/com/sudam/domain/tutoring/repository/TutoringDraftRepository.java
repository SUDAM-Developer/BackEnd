package com.sudam.domain.tutoring.repository;

import com.sudam.domain.tutoring.entity.TutoringDraft;
import com.sudam.domain.tutoring.enums.TutoringDraftStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface TutoringDraftRepository extends JpaRepository<TutoringDraft, Long> {

    // 선생님의 저장본 (SAVED는 선생님당 1건).
    Optional<TutoringDraft> findByTeacherIdAndStatus(Long teacherId, TutoringDraftStatus status);

    // 탈퇴 때 연락처가 든 저장본을 지운다 (결제 요청의 연결은 FK ON DELETE SET NULL로 풀린다).
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("delete from TutoringDraft d where d.teacher.id = :teacherId")
    int deleteByTeacherId(@Param("teacherId") Long teacherId);
}
