package com.sudam.domain.record.repository;

import com.sudam.domain.record.entity.SessionProgress;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;

public interface SessionProgressRepository extends JpaRepository<SessionProgress, Long> {

    // 과외의 기준 날짜보다 앞선 회차의 진도를 최근 회차부터. 교재별 첫 행이 그 교재의 지난 끝 진도다.
    @Query("""
            select new com.sudam.domain.record.repository.TextbookLastPosition(p.textbook.id, p.endPosition)
            from SessionProgress p
            join p.session s
            where s.tutoring.id = :tutoringId and s.sessionDate < :date
            order by s.sessionDate desc, s.startTime desc nulls first, s.id desc
            """)
    List<TextbookLastPosition> findPositionsBefore(@Param("tutoringId") Long tutoringId,
                                                   @Param("date") LocalDate date);

    // 사이클 인정 회차의 진도를 ERD 회차 정렬 순서로. 교재는 라벨을 만들 때 쓰므로 함께 가져온다.
    @Query("""
            select p from SessionProgress p
            join fetch p.textbook
            join p.session s
            where s.cycle.id = :cycleId and s.isRecognized = true
            order by s.sessionDate, s.startTime asc nulls last, s.id
            """)
    List<SessionProgress> findAllRecognizedInCycle(@Param("cycleId") Long cycleId);

    // 회원 탈퇴: 선생님의 모든 과외 회차 진도를 지운다. 기록과 함께 '수업 기록'이라 남기지 않는다.
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            delete from SessionProgress p
            where p.session.id in (select s.id from Session s where s.tutoring.teacher.id = :teacherId)
            """)
    int deleteAllByTeacherId(@Param("teacherId") Long teacherId);

    // 회차의 진도. 기록 화면 수정 모드가 교재 목록과 같은 순서로 보여 주도록 교재 ID 순이다.
    List<SessionProgress> findAllBySessionIdOrderByTextbookId(Long sessionId);

    // 여러 회차의 진도를 한 번에. 교재 이름을 쓰므로 함께 가져온다 (교재 ID 순).
    @Query("""
            select p from SessionProgress p
            join fetch p.textbook t
            where p.session.id in :sessionIds
            order by t.id
            """)
    List<SessionProgress> findAllWithTextbookBySessionIdIn(@Param("sessionIds") Collection<Long> sessionIds);

    // 회차의 진도를 지운다. 기록 수정이 진도를 통째로 바꿀 때 쓴다.
    // Hibernate는 flush 때 INSERT를 DELETE보다 먼저 보내 같은 교재 행이 유니크 제약에 걸리므로, 벌크 DELETE로 바로 지운다.
    @Modifying
    @Query("delete from SessionProgress p where p.session.id = :sessionId")
    void deleteAllBySessionId(@Param("sessionId") Long sessionId);
}
