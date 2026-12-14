package com.sudam.domain.intro.repository;

import com.sudam.domain.intro.entity.TeacherIntro;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface TeacherIntroRepository extends JpaRepository<TeacherIntro, Long> {

    // 소개서와 칸을 한 번에 읽는다 (칸은 최대 8개).
    @EntityGraph(attributePaths = "sections")
    Optional<TeacherIntro> findByTeacherId(Long teacherId);

    // 설정 '진단만 봄' (1.2.5).
    boolean existsByTeacherIdAndDiagnosedAtIsNotNull(Long teacherId);

    // 탈퇴 때 소개서를 지운다. 칸을 먼저 지워야 FK에 걸리지 않는다.
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("delete from TeacherIntroSection s where s.intro.id in "
            + "(select i.id from TeacherIntro i where i.teacher.id = :teacherId)")
    int deleteSectionsByTeacherId(@Param("teacherId") Long teacherId);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("delete from TeacherIntro i where i.teacher.id = :teacherId")
    int deleteByTeacherId(@Param("teacherId") Long teacherId);
}
