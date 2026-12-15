package com.sudam.domain.schedule.repository;

import com.sudam.domain.schedule.entity.TeacherEvent;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;

public interface TeacherEventRepository extends JpaRepository<TeacherEvent, Long> {

    // 기간 안의 선생님 일정 (삭제 제외), 날짜 → 등록순. 학생 이름을 쓰므로 과외를 함께 읽는다.
    // tutoringId가 있으면 그 과외 일정만 본다 (daily의 한 과외 보기).
    @Query("""
            select e from TeacherEvent e left join fetch e.tutoring
            where e.teacher.id = :teacherId and e.deletedAt is null
              and e.eventDate between :from and :to
              and (:tutoringId is null or e.tutoring.id = :tutoringId)
            order by e.eventDate, e.id
            """)
    List<TeacherEvent> findActiveIn(@Param("teacherId") Long teacherId, @Param("from") LocalDate from,
                                    @Param("to") LocalDate to, @Param("tutoringId") Long tutoringId);

    // 학부모에게 공유한 과외 일정 (삭제 제외), 날짜 → 등록순. 학부모 링크 '다가오는 일정'과 학부모 캘린더 피드가 쓴다.
    @Query("""
            select e from TeacherEvent e
            where e.tutoring.id = :tutoringId and e.shareWithParent = true and e.deletedAt is null
              and e.eventDate between :from and :to
            order by e.eventDate, e.id
            """)
    List<TeacherEvent> findSharedIn(@Param("tutoringId") Long tutoringId, @Param("from") LocalDate from,
                                    @Param("to") LocalDate to);
}
