package com.sudam.domain.session.repository;

import org.springframework.data.jpa.repository.Modifying;
import com.sudam.domain.session.entity.SessionTimeChange;
import com.sudam.domain.session.enums.TimeChangeStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface SessionTimeChangeRepository extends JpaRepository<SessionTimeChange, Long> {

    // 과외 · 선생님을 함께 읽는다 (반영 · 공유 메시지에서 소유 확인).
    @Query("""
            select c from SessionTimeChange c join fetch c.tutoring t join fetch t.teacher
            where c.id = :id
            """)
    Optional<SessionTimeChange> findWithTutoringById(@Param("id") Long id);

    // 과외들의 기간 안 요청 (daily '시간 바꾸기 요청 중' 표시, 같은 회차 이전 요청 대체).
    @Query("""
            select c from SessionTimeChange c
            where c.tutoring.id in :tutoringIds and c.status = :status
              and c.targetDate between :from and :to
            """)
    List<SessionTimeChange> findByStatusIn(@Param("tutoringIds") Collection<Long> tutoringIds,
                                           @Param("status") TimeChangeStatus status,
                                           @Param("from") LocalDate from, @Param("to") LocalDate to);

    // 과외의 이 상태 요청 전부 (수업 종료 때 보내기 전 요청을 취소한다).
    List<SessionTimeChange> findAllByTutoringIdAndStatus(Long tutoringId, TimeChangeStatus status);

    // 지울 회차를 가리키는 시간 바꾸기 이력 (수업 종료 때 회차보다 먼저 지운다).
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("delete from SessionTimeChange c where c.session.id in :sessionIds")
    int deleteAllBySessionIdIn(@Param("sessionIds") Collection<Long> sessionIds);
}
