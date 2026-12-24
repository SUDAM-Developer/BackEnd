package com.sudam.domain.consult.repository;

import com.sudam.domain.consult.entity.ConsultStudent;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface ConsultStudentRepository extends JpaRepository<ConsultStudent, Long> {

    // 선생님이 가장 최근에 넣은 상담 학생 (지운 것 제외). 준비 카드 ②가 다시 열 학생이다.
    Optional<ConsultStudent> findTopByTeacherIdAndDeletedAtIsNullOrderByIdDesc(Long teacherId);

    // 학생 상세에서 이어갈 상담 학생: 이 과외용으로 넣었고 아직 연결하지 않은 가장 최근 것 (입금 확인 중).
    Optional<ConsultStudent> findTopByTargetTutoringIdAndTutoringIsNullAndDeletedAtIsNullOrderByIdDesc(
            Long targetTutoringId);

    // 탈퇴하면 상담 학생 정보를 지운다 (학생 이름 · 상담 메모가 들어 있다).
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("delete from ConsultStudent c where c.teacher.id = :teacherId")
    int deleteByTeacherId(@Param("teacherId") Long teacherId);

    // [커리큘럼 초안 받기]를 한 줄로 세운다 (SELECT … FOR UPDATE). 같은 학생을 두 번 눌러도 생성은 하나만 진행된다.
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from ConsultStudent c where c.id = :id")
    Optional<ConsultStudent> findByIdForUpdate(@Param("id") Long id);
}
