package com.sudam.domain.curriculum.repository;

import com.sudam.domain.curriculum.entity.Curriculum;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface CurriculumRepository extends JpaRepository<Curriculum, Long> {

    // 생성 끝을 한 줄로 세운다 (SELECT … FOR UPDATE). 단계 · 교재는 지연 로딩으로 읽는다.
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from Curriculum c where c.id = :id")
    Optional<Curriculum> findByIdForUpdate(@Param("id") Long id);

    // 생성 시작이 고치기와 한 줄로 서도록 상담 학생 기준으로 잠근다 (SELECT … FOR UPDATE).
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from Curriculum c where c.consultStudent.id = :consultStudentId")
    Optional<Curriculum> findByConsultStudentIdForUpdate(@Param("consultStudentId") Long consultStudentId);

    // 상담 학생 1명당 1개 (UNIQUE).
    Optional<Curriculum> findByConsultStudentId(Long consultStudentId);

    // 준비 카드 ② '커리큘럼을 받음'과 ③ 이동: 생성에 성공한 가장 최근 커리큘럼.
    Optional<Curriculum> findTopByTeacherIdAndGeneratedAtIsNotNullAndDeletedAtIsNullOrderByIdDesc(Long teacherId);

    // 학생 상세 커리큘럼 카드 (7.2.3): 이 과외를 만든 커리큘럼.
    Optional<Curriculum> findByTutoringId(Long tutoringId);

    // 학생 상세 커리큘럼 카드 (7.2.3): 이 과외용으로 받았지만 아직 확정 연결하지 않은 가장 최근 커리큘럼.
    Optional<Curriculum> findTopByConsultStudentTargetTutoringIdAndTutoringIsNullAndGeneratedAtIsNotNullAndDeletedAtIsNullOrderByIdDesc(
            Long targetTutoringId);

    // 준비 카드 ③ [이 커리큘럼으로 과외 만들기]를 눌렀는지 (과외로 만들었으면 넘긴 시각도 있다).
    boolean existsByTeacherIdAndHandedOffAtIsNotNullAndDeletedAtIsNull(Long teacherId);

    // 준비 카드 ④ 커리큘럼으로 만든 과외가 있는지.
    boolean existsByTeacherIdAndTutoringIsNotNullAndDeletedAtIsNull(Long teacherId);

    // 준비 카드 ④ 이동: 넘기기를 눌렀지만 아직 과외를 저장하지 않은 가장 최근 커리큘럼 (과외 만들기 다시 시작).
    Optional<Curriculum> findTopByTeacherIdAndHandedOffAtIsNotNullAndTutoringIsNullAndDeletedAtIsNullOrderByIdDesc(
            Long teacherId);

    // 탈퇴하면 커리큘럼을 지운다. 단계 · 교재를 먼저 지워야 FK에 걸리지 않는다.
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("delete from CurriculumStage s where s.curriculum.id in "
            + "(select c.id from Curriculum c where c.teacher.id = :teacherId)")
    int deleteStagesByTeacherId(@Param("teacherId") Long teacherId);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("delete from CurriculumTextbook t where t.curriculum.id in "
            + "(select c.id from Curriculum c where c.teacher.id = :teacherId)")
    int deleteTextbooksByTeacherId(@Param("teacherId") Long teacherId);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("delete from Curriculum c where c.teacher.id = :teacherId")
    int deleteByTeacherId(@Param("teacherId") Long teacherId);
}
