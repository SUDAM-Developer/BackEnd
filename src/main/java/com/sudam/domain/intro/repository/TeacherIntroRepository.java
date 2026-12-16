package com.sudam.domain.intro.repository;

import com.sudam.domain.intro.entity.TeacherIntro;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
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

    // 생성 시작 · 끝을 한 줄로 세운다 (SELECT … FOR UPDATE). 같은 선생님이 [무료 진단 받기]를 두 번 눌러도 하나만 PENDING이 된다.
    // 칸은 함께 잠그지 않는다. 끝낼 때 지연 로딩으로 읽는다 (최대 8개).
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select i from TeacherIntro i where i.teacher.id = :teacherId")
    Optional<TeacherIntro> findByTeacherIdForUpdate(@Param("teacherId") Long teacherId);
}
