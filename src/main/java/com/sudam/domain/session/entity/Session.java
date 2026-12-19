package com.sudam.domain.session.entity;

import com.sudam.domain.cycle.entity.Cycle;
import com.sudam.domain.session.enums.CancelReason;
import com.sudam.domain.session.enums.SessionStatus;
import com.sudam.domain.session.enums.SessionType;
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
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;

/**
 * 수업 회차. 예정 회차는 저장하지 않고 반복 일정(tutoring_schedules)으로 계산하며,
 * 기록 · 휴강 · 보강처럼 "무언가 일어난" 회차만 이 테이블에 남는다 (ERD 5. 수업 도메인).
 *
 * <p>시간을 바꾼 회차(5.2.4)는 바뀐 시각을 start_time · end_time에 두고 time_changed_at을 남긴다.
 */
@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Table(
        name = "sessions",
        uniqueConstraints = @UniqueConstraint(
                name = "uk_sessions_schedule_original_date",
                columnNames = {"schedule_id", "original_date"}
        ),
        indexes = {
                @Index(name = "idx_sessions_tutoring_date", columnList = "tutoring_id, session_date"),
                @Index(name = "idx_sessions_cycle_recognized_date", columnList = "cycle_id, is_recognized, session_date")
        }
)
public class Session extends BaseTimeEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "tutoring_id", nullable = false)
    private Tutoring tutoring;

    // 소속 사이클. 기록(COMPLETED)은 저장 시점의 진행 중 사이클, 미인정 휴강 · 예정 행은 NULL이고 소속은 날짜로 계산한다.
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "cycle_id")
    private Cycle cycle;

    // 반복 일정에서 나온 회차만 값이 있다. 보강 · 추가 회차는 NULL.
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "schedule_id")
    private TutoringSchedule schedule;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private SessionType sessionType;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private SessionStatus status;

    // 실제 수업 날짜.
    @Column(nullable = false)
    private LocalDate sessionDate;

    // 시간을 바꾼 회차와 보강 · 추가 회차만 값이 있다 (시간을 바꿔도 수업 길이는 그대로).
    private LocalTime startTime;

    private LocalTime endTime;

    // 반복 일정상 원래 날짜. 정규 회차 기록은 sessionDate와 같다.
    private LocalDate originalDate;

    // 인정 회차 여부. 기록은 TRUE, 휴강은 정책에 따라, 예정 행은 NULL.
    private Boolean isRecognized;

    // 휴강 사유와 휴강 처리 시각. 휴강(CANCELED) 행만 값이 있다.
    @Enumerated(EnumType.STRING)
    @Column(length = 20)
    private CancelReason cancelReason;

    private LocalDateTime canceledAt;

    // 수업 시간 바꾸기(5.2.4)를 반영한 시각. 있으면 일정 목록에 '· 시간 변경'.
    private LocalDateTime timeChangedAt;
    
    @Builder(access = AccessLevel.PRIVATE)
    private Session(Tutoring tutoring, Cycle cycle, TutoringSchedule schedule, SessionType sessionType,
                    SessionStatus status, LocalDate sessionDate, LocalTime startTime, LocalTime endTime,
                    LocalDate originalDate, Boolean isRecognized, CancelReason cancelReason, LocalDateTime canceledAt) {
        this.tutoring = tutoring;
        this.cycle = cycle;
        this.schedule = schedule;
        this.sessionType = sessionType;
        this.status = status;
        this.sessionDate = sessionDate;
        this.startTime = startTime;
        this.endTime = endTime;
        this.originalDate = originalDate;
        this.isRecognized = isRecognized;
        this.cancelReason = cancelReason;
        this.canceledAt = canceledAt;
    }

    /***
     * 함수 기능: 반복 일정의 회차를 기록 완료 상태로 만든다 (4.1.1). 정규 회차의 기록은 항상 인정 회차다.
     * @param tutoring 과외
     * @param cycle 저장 시점의 진행 중 사이클 (호출 전에 과외 행을 잠그고 조회한 것)
     * @param schedule 회차가 속한 반복 일정
     * @param originalDate 반복 일정상 수업 날짜 (= 실제 수업 날짜)
     * @return REGULAR · COMPLETED · 인정 회차
     */
    public static Session completeRegular(Tutoring tutoring, Cycle cycle, TutoringSchedule schedule,
                                          LocalDate originalDate) {
        return completeRegular(tutoring, cycle, schedule, originalDate, originalDate);
    }

    // [그 수업으로] (4.1.1 ±3일): 예정일은 original_date에 남기고 실제 수업 날짜를 session_date에 둔다.
    public static Session completeRegular(Tutoring tutoring, Cycle cycle, TutoringSchedule schedule,
                                          LocalDate originalDate, LocalDate sessionDate) {
        return Session.builder()
                .tutoring(tutoring)
                .cycle(cycle)
                .schedule(schedule)
                .sessionType(SessionType.REGULAR)
                .status(SessionStatus.COMPLETED)
                .sessionDate(sessionDate)
                .originalDate(originalDate)
                .isRecognized(true)
                .build();
    }

    // 일정에 없는 날 한 수업을 추가 회차로 기록한다 (4.1.1 [추가 회차로]). 입력 칸이 없어 시각은 비워 둔다.
    public static Session completeExtra(Tutoring tutoring, Cycle cycle, LocalDate date) {
        return Session.builder()
                .tutoring(tutoring)
                .cycle(cycle)
                .sessionType(SessionType.EXTRA)
                .status(SessionStatus.COMPLETED)
                .sessionDate(date)
                .isRecognized(true)
                .build();
    }

    /***
     * 함수 기능: 저장 전 반복 일정 회차를 휴강 행으로 만든다 (5.2.1).
     * @param tutoring 과외
     * @param cycle 인정 휴강이면 진행 중 사이클, 미인정 휴강이면 null (소속은 날짜로 계산한다)
     * @param schedule 회차가 속한 반복 일정
     * @param originalDate 반복 일정상 수업 날짜 (= 실제 수업 날짜)
     * @param reason 휴강 사유
     * @param recognized 인정 회차 여부
     * @param canceledAt 휴강 처리 시각
     * @return REGULAR · CANCELED 회차
     */
    public static Session cancelRegular(Tutoring tutoring, Cycle cycle, TutoringSchedule schedule,
                                        LocalDate originalDate, CancelReason reason, boolean recognized,
                                        LocalDateTime canceledAt) {
        return Session.builder()
                .tutoring(tutoring)
                .cycle(cycle)
                .schedule(schedule)
                .sessionType(SessionType.REGULAR)
                .status(SessionStatus.CANCELED)
                .sessionDate(originalDate)
                .originalDate(originalDate)
                .isRecognized(recognized)
                .cancelReason(reason)
                .canceledAt(canceledAt)
                .build();
    }

    /***
     * 함수 기능: 학부모가 고른 보강 후보로 보강 예정 회차를 만든다.
     * @param tutoring 과외
     * @param date 보강 날짜
     * @param startTime 시작 시각
     * @param endTime 종료 시각 (시작 + 휴강한 회차의 수업 길이, 후보에 저장된 값)
     * @return MAKEUP · SCHEDULED 회차
     */
    public static Session scheduleMakeup(Tutoring tutoring, LocalDate date, LocalTime startTime, LocalTime endTime) {
        return Session.builder()
                .tutoring(tutoring)
                .sessionType(SessionType.MAKEUP)
                .status(SessionStatus.SCHEDULED)
                .sessionDate(date)
                .startTime(startTime)
                .endTime(endTime)
                .build();
    }

    /***
     * 함수 기능: 저장된 예정 회차(보강 · 시간 변경, SCHEDULED)를 휴강으로 바꾼다. 상태 검사는 호출하는 쪽이 한다.
     * @param cycle 인정 휴강이면 진행 중 사이클, 미인정 휴강이면 null
     * @param reason 휴강 사유
     * @param recognized 인정 회차 여부
     * @param canceledAt 휴강 처리 시각
     */
    public void cancel(Cycle cycle, CancelReason reason, boolean recognized, LocalDateTime canceledAt) {
        this.cycle = cycle;
        this.status = SessionStatus.CANCELED;
        this.isRecognized = recognized;
        this.cancelReason = reason;
        this.canceledAt = canceledAt;
    }

    /***
     * 함수 기능: 저장된 예정 회차(보강 · 시간 변경, SCHEDULED)를 기록 완료로 바꾼다. 기록은 항상 인정 회차다.
     *          시각 · 회차 타입은 그대로 두므로 시간을 바꾼 회차는 바뀐 시각이 남는다. 상태 검사는 호출하는 쪽이 한다.
     * @param cycle 저장 시점의 진행 중 사이클
     * @param sessionDate 실제 수업 날짜. [그 수업으로]면 예정일과 다르다 (원래 날짜는 original_date에 남는다)
     */
    public void complete(Cycle cycle, LocalDate sessionDate) {
        this.cycle = cycle;
        this.sessionDate = sessionDate;
        this.status = SessionStatus.COMPLETED;
        this.isRecognized = true;
    }

    /***
     * 함수 기능: 아직 저장 행이 없는 반복 일정 회차의 시간을 바꾼다 (5.2.4). 예정(SCHEDULED) 그대로 바뀐 시각만 담은 행을 만든다.
     *          이후 기록 · 휴강은 이 행(sessionId)으로 한다.
     * @param originalDate 반복 일정상 날짜 (= 수업 날짜, 날짜는 바꾸지 않는다)
     */
    public static Session scheduleTimeChangedRegular(Tutoring tutoring, TutoringSchedule schedule, LocalDate originalDate,
                                                     LocalTime startTime, LocalTime endTime, LocalDateTime changedAt) {
        Session session = Session.builder()
                .tutoring(tutoring)
                .schedule(schedule)
                .sessionType(SessionType.REGULAR)
                .status(SessionStatus.SCHEDULED)
                .sessionDate(originalDate)
                .originalDate(originalDate)
                .startTime(startTime)
                .endTime(endTime)
                .build();
        session.timeChangedAt = changedAt;
        return session;
    }

    /***
     * 함수 기능: 이미 저장된 예정 회차(보강 · 시간을 바꾼 회차)의 시각만 바꾼다 (5.2.4). 날짜 · 종류 · 상태는 그대로다.
     */
    public void changeTime(LocalTime startTime, LocalTime endTime, LocalDateTime changedAt) {
        this.startTime = startTime;
        this.endTime = endTime;
        this.timeChangedAt = changedAt;
    }
}
