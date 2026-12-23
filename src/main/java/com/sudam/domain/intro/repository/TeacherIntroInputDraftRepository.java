package com.sudam.domain.intro.repository;

import com.sudam.domain.intro.entity.TeacherIntroInputDraft;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface TeacherIntroInputDraftRepository extends JpaRepository<TeacherIntroInputDraft, Long> {

    Optional<TeacherIntroInputDraft> findByTeacherId(Long teacherId);

    // 탈퇴 때 작성 중이던 입력을 지운다.
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("delete from TeacherIntroInputDraft d where d.teacher.id = :teacherId")
    int deleteByTeacherId(@Param("teacherId") Long teacherId);
}
