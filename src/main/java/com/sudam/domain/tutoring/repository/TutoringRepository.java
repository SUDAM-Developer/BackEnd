package com.sudam.domain.tutoring.repository;

import com.sudam.domain.tutoring.entity.Tutoring;
import com.sudam.domain.tutoring.enums.TutoringStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface TutoringRepository extends JpaRepository<Tutoring, Long> {

    // 사이클 잠금 기준 (SELECT … FOR UPDATE). 사이클을 열고 닫는 모든 쪽 — 과외 만들기 · 정산 실행 · 수업 종료 · 수업료 변경 —
    // 은 같은 트랜잭션에서 이 메서드로 과외 행을 먼저 잠근 뒤 진행 중 사이클을 조회 · 변경한다.
    // in_progress_key 생성 열이 없어 '진행 중 사이클은 과외당 1개'를 이 잠금으로 보장한다.
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select t from Tutoring t where t.id = :id")
    Optional<Tutoring> findByIdForUpdate(@Param("id") Long id);

    // 선생님에게 과외가 하나라도 있는지 (삭제 · 종료 포함). 시연용 가상 데이터 실행기가 이미 만들었는지 판단할 때 쓴다.
    boolean existsByTeacherId(Long teacherId);

    // 선생님의 가장 최근 과외 (삭제 제외, 종료 포함). id는 생성 순서와 같다. 과외 만들기 4/5의 지난 계좌 불러오기에 쓴다.
    Optional<Tutoring> findTopByTeacherIdAndDeletedAtIsNullOrderByIdDesc(Long teacherId);

    // 선생님의 과외 중 상태가 같고 삭제되지 않은 것 (tutoringId 오름차순). 수업 중 과외는 status = ACTIVE로 부른다.
    List<Tutoring> findAllByTeacherIdAndStatusAndDeletedAtIsNullOrderById(Long teacherId, TutoringStatus status);

    // 선생님의 과외 중 상태가 statuses에 들고 삭제되지 않은 것 (tutoringId 오름차순). 학생 목록의 status 필터에 쓴다.
    List<Tutoring> findAllByTeacherIdAndStatusInAndDeletedAtIsNullOrderById(Long teacherId,
                                                                           Collection<TutoringStatus> statuses);

    // 선생님의 삭제되지 않은 과외 전체 (종료 포함). 회원 탈퇴가 과외를 논리 삭제할 때 쓴다.
    List<Tutoring> findAllByTeacherIdAndDeletedAtIsNull(Long teacherId);

    // 선생님의 삭제되지 않은 과외 전체 (종료 포함, tutoringId 오름차순).
    List<Tutoring> findAllByTeacherIdAndDeletedAtIsNullOrderById(Long teacherId);

    // 모든 선생님의 과외 중 상태가 같고 삭제되지 않은 것. 선생님 기록 알림 스케줄러(#163)가 수업 중 과외를 찾을 때 쓴다.
    List<Tutoring> findAllByStatusAndDeletedAtIsNull(TutoringStatus status);

    // 선생님의 삭제되지 않은 과외 중 상태가 같은 것의 수. 학생 목록 activeCount(수업 중 과외 수)에 쓴다.
    long countByTeacherIdAndStatusAndDeletedAtIsNull(Long teacherId, TutoringStatus status);
}
