package com.sudam.domain.schedule.repository;

import com.sudam.domain.schedule.entity.TeacherEvent;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.time.LocalDateTime;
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

    // 회원 탈퇴: 선생님 일정을 모두 논리 삭제하고 메모(학생 이야기가 들어갈 수 있음)를 파기한다.
    // 이미 지운 일정은 삭제 시각을 그대로 둔다.
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            update TeacherEvent e set e.memo = null, e.deletedAt = coalesce(e.deletedAt, :now)
            where e.teacher.id = :teacherId
            """)
    int deleteAllByTeacherId(@Param("teacherId") Long teacherId, @Param("now") LocalDateTime now);
}
