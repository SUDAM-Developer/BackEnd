package com.sudam.domain.session.entity;

import com.sudam.domain.session.enums.TimeChangeStatus;
import com.sudam.domain.session.service.LessonRef;
import com.sudam.domain.session.service.LessonSlot;
import com.sudam.domain.tutoring.entity.Tutoring;
import com.sudam.domain.tutoring.entity.TutoringSchedule;
import com.sudam.global.entity.BaseTimeEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;

/**
 * 수업 시간 바꾸기 요청 (ERD session_time_changes, 5.2.4). 요청만으로는 회차가 바뀌지 않고,
 * 카톡을 보냈다는 확인(웹훅 또는 선생님의 '보냈어요')을 받으면 회차에 반영한다.
 */
@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Table(name = "session_time_changes")
public class SessionTimeChange extends BaseTimeEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "tutoring_id", nullable = false)
    private Tutoring tutoring;

    // 반복 일정 회차를 바꿀 때
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "schedule_id")
    private TutoringSchedule schedule;

    // 이미 저장된 회차를 바꿀 때, 또는 반영 후 생긴 회차
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "session_id")
    private Session session;

    // 그 회차 날짜 (반복 일정이면 original_date)
    @Column(nullable = false)
    private LocalDate targetDate;

    @Column(nullable = false)
    private LocalTime beforeStartTime;

    @Column(nullable = false)
    private LocalTime beforeEndTime;

    @Column(nullable = false)
    private LocalTime afterStartTime;

    @Column(nullable = false)
    private LocalTime afterEndTime;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private TimeChangeStatus status;

    private LocalDateTime appliedAt;

    /***
     * 함수 기능: 회차의 시간을 바꿔 달라는 요청을 만든다 (REQUESTED). 끝 시각은 원래 수업 길이를 지킨 값을 받는다.
     * @param lesson   바꿀 회차 (저장 행이면 session, 아니면 schedule + 원래 날짜)
     * @param schedule 반복 일정 회차면 그 일정, 아니면 null
     * @param session  저장된 회차면 그 행, 아니면 null
     */
    public static SessionTimeChange request(Tutoring tutoring, LessonSlot lesson, TutoringSchedule schedule,
                                            Session session, LocalTime afterStartTime, LocalTime afterEndTime) {
        SessionTimeChange change = new SessionTimeChange();
        change.tutoring = tutoring;
        change.schedule = schedule;
        change.session = session;
        change.targetDate = lesson.isStored() ? lesson.date() : lesson.originalDate();
        change.beforeStartTime = lesson.startTime();
        change.beforeEndTime = lesson.endTime();
        change.afterStartTime = afterStartTime;
        change.afterEndTime = afterEndTime;
        change.status = TimeChangeStatus.REQUESTED;
        return change;
    }

    /***
     * 함수 기능: 회차에 반영했다. 반복 일정 회차였으면 반영하며 생긴 행을 남긴다.
     */
    public void apply(Session appliedSession, LocalDateTime at) {
        this.session = appliedSession;
        this.status = TimeChangeStatus.APPLIED;
        this.appliedAt = at;
    }

    // 같은 회차의 새 요청으로 대체됐거나, 반영 때 검사에 걸렸다.
    public void cancel() {
        this.status = TimeChangeStatus.CANCELED;
    }

    public boolean isRequested() {
        return status == TimeChangeStatus.REQUESTED;
    }

    // 회차를 다시 찾을 때 쓰는 참조. 저장된 회차면 sessionId, 아니면 (scheduleId, 원래 날짜).
    public LessonRef lessonRef() {
        return session != null
                ? LessonRef.ofSession(session.getId())
                : LessonRef.ofSchedule(schedule.getId(), targetDate);
    }

    // 일정 목록의 회차와 같은 회차인지 (pendingTimeChange 표시).
    public boolean isFor(LessonSlot slot) {
        if (session != null) {
            return session.getId().equals(slot.sessionId());
        }
        return schedule.getId().equals(slot.scheduleId()) && targetDate.equals(slot.originalDate());
    }
}
