package com.sudam.domain.tutoring.dto.response;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.sudam.domain.participant.entity.Participant;
import com.sudam.domain.participant.enums.NotificationConsent;
import com.sudam.domain.session.service.CycleTimeline;
import com.sudam.domain.tutoring.entity.Tutoring;
import com.sudam.domain.tutoring.entity.TutoringSchedule;
import com.sudam.domain.tutoring.enums.TutoringStatus;
import com.sudam.domain.tutoring.service.GradeLabel;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.Comparator;
import java.util.List;

/**
 * 학생 목록 (GET /api/v1/tutorings).
 * @param activeCount 수업 중 과외 수. status 필터와 상관없다 ([+ 과외 만들기] 시트 문구 · 구독 판단)
 * @param items 과외 카드 (tutoringId 오름차순). 없으면 빈 목록
 */
public record TutoringListResponse(long activeCount, List<Item> items) {

    /**
     * 학생 카드 1장.
     * @param tutoringId 과외 ID
     * @param studentName 학생 이름
     * @param subjectName 과목 이름 (예: 영어 · 수학)
     * @param gradeLevel 오늘 기준 학년 (0 = 기타, 13 이상 = 졸업)
     * @param gradeLabel 학년 라벨 (예: 고1, 졸업, 기타 직접 입력값)
     * @param status ACTIVE / ENDED
     * @param schedules 오늘 적용 중인 반복 일정 (요일 → 시작 시각 순)
     * @param cycle 진행 중 사이클 (정산 n/m회차)
     * @param parentStatus 학부모 연결 요약
     */
    public record Item(
            Long tutoringId,
            String studentName,
            String subjectName,
            int gradeLevel,
            String gradeLabel,
            TutoringStatus status,
            List<ScheduleItem> schedules,
            CycleItem cycle,
            ParentStatus parentStatus
    ) {

        /***
         * 함수 기능: 과외와 함께 읽은 일정 · 사이클 · 학부모로 카드를 만든다.
         * @param tutoring 과외
         * @param schedules 과외의 오늘 적용 중인 반복 일정
         * @param timeline 과외의 사이클 타임라인
         * @param parents 과외의 삭제되지 않은 학부모
         * @param today 학년 계산 기준일
         * @return 카드
         */
        public static Item of(Tutoring tutoring, List<TutoringSchedule> schedules, CycleTimeline timeline,
                              List<Participant> parents, LocalDate today) {
            int gradeLevel = GradeLabel.currentLevel(tutoring.getGradeLevel(), tutoring.getGradeSchoolYear(), today);
            return new Item(
                    tutoring.getId(),
                    tutoring.getStudentName(),
                    tutoring.subjectNames(),
                    gradeLevel,
                    GradeLabel.label(gradeLevel, tutoring.getGradeOther()),
                    tutoring.getStatus(),
                    schedules.stream()
                            .sorted(Comparator.comparing(TutoringSchedule::getDayOfWeek)
                                    .thenComparing(TutoringSchedule::getStartTime))
                            .map(ScheduleItem::from)
                            .toList(),
                    new CycleItem(timeline.currentCycleNo(), timeline.recognizedCount(),
                            timeline.settlementSessionCount()),
                    ParentStatus.of(parents)
            );
        }
    }

    /**
     * @param dayOfWeek 요일 (1 = 월 ~ 7 = 일)
     * @param startTime 시작 시각 (HH:mm)
     * @param endTime 종료 시각 (HH:mm)
     */
    public record ScheduleItem(
            int dayOfWeek,
            @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "HH:mm") LocalTime startTime,
            @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "HH:mm") LocalTime endTime
    ) {

        public static ScheduleItem from(TutoringSchedule schedule) {
            return new ScheduleItem(schedule.getDayOfWeek(), schedule.getStartTime(), schedule.getEndTime());
        }
    }

    /**
     * @param cycleNo 진행 중 사이클 번호 (종료 과외는 마지막 사이클 다음 번호)
     * @param recognizedCount 그 사이클의 인정 회차 수
     * @param settlementSessionCount 그 사이클의 정산 회차
     */
    public record CycleItem(int cycleNo, int recognizedCount, int settlementSessionCount) {
    }

    // 학부모 연결 요약. 참여자별 상태(receiveStatus)는 학생 상세에만 있다.
    public enum ParentStatus {
        ACCEPTED, // 수신 동의: 한 명이라도 동의
        PENDING; // 동의 대기

        public static ParentStatus of(List<Participant> parents) {
            return parents.stream().anyMatch(parent -> parent.getNotificationConsent() == NotificationConsent.AGREED)
                    ? ACCEPTED : PENDING;
        }
    }
}
