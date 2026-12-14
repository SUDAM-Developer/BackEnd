package com.sudam.domain.consult.repository;

import com.sudam.domain.consult.entity.ConsultStudent;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface ConsultStudentRepository extends JpaRepository<ConsultStudent, Long> {

    // 선생님이 가장 최근에 넣은 상담 학생 (지운 것 제외). 준비 카드 ②가 다시 열 학생이다.
    Optional<ConsultStudent> findTopByTeacherIdAndDeletedAtIsNullOrderByIdDesc(Long teacherId);

    // 탈퇴하면 상담 학생 정보를 지운다 (학생 이름 · 상담 메모가 들어 있다).
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("delete from ConsultStudent c where c.teacher.id = :teacherId")
    int deleteByTeacherId(@Param("teacherId") Long teacherId);
}
