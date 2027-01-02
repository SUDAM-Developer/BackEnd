package com.sudam.domain.record.service;

import com.sudam.domain.cycle.enums.CycleStatus;
import com.sudam.domain.record.exception.RecordException;
import com.sudam.domain.record.exception.code.RecordErrorCode;
import com.sudam.domain.session.enums.SessionStatus;
import com.sudam.domain.session.enums.SessionType;
import com.sudam.domain.session.repository.SessionRepository;
import com.sudam.domain.session.repository.TutoringLastSettledDate;
import com.sudam.domain.session.service.LessonCalendar;
import com.sudam.domain.session.service.LessonRef;
import com.sudam.domain.session.service.LessonSlot;
import com.sudam.domain.tutoring.entity.Tutoring;
import com.sudam.domain.tutoring.enums.TutoringStatus;
import com.sudam.domain.tutoring.repository.TutoringScheduleRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;

// 기록할 회차 찾기.
@Component
@RequiredArgsConstructor
public class RecordLessonFinder {

    // 기록 날짜와 예정일이 이만큼 안이면 [그 수업으로] 기록할 수 있다 (4.1.1).
    public static final int MAX_MOVE_DAYS = 3;

    private final TutoringScheduleRepository tutoringScheduleRepository;
    private final LessonCalendar lessonCalendar;
    private final SessionRepository sessionRepository;

    /***
     * 함수 기능: 기록할 회차를 찾고, 기록할 수 있는 회차인지 확인한다.
     * @param tutoring 요청 경로의 과외 (소유권 검사가 끝난 것)
     * @param ref sessionId 또는 (scheduleId, originalDate)
     * @return 기록할 회차. 저장 전 정규 회차이거나 저장된 SCHEDULED 회차다
     */
    public LessonSlot find(Tutoring tutoring, LessonRef ref) {
        LessonSlot lesson = locate(tutoring, ref);
        checkRecordable(tutoring, ref, lesson);
        return lesson;
    }

    /***
     * 함수 기능: 기록 화면에 열 회차를 찾는다. sessionId로 연 기록한(COMPLETED) 회차는 수정 모드로 열도록
     *          기록 가능 검사 없이 돌려주고, 그 밖의 회차는 find와 같은 검사를 한다.
     * @param tutoring 요청 경로의 과외 (소유권 검사가 끝난 것)
     * @param ref sessionId 또는 (scheduleId, originalDate)
     * @return 기록 화면에 열 회차. 기록할 회차이거나 sessionId로 연 기록한 회차다
     */
    public LessonSlot findForForm(Tutoring tutoring, LessonRef ref) {
        // 종료한 과외는 기록한 회차만 보기로 연다 (3차 QA). 기록 안 한 회차는 지금처럼 RECORD404_4다.
        if (tutoring.getStatus() == TutoringStatus.ENDED && ref.isStored()) {
            return lessonCalendar.findRecordedLesson(tutoring, ref.sessionId())
                    .orElseThrow(() -> new RecordException(RecordErrorCode.SESSION_NOT_FOUND));
        }
        LessonSlot lesson = locate(tutoring, ref);
        // 기록한 회차는 일정 탭이 항상 sessionId를 주므로, (scheduleId, originalDate)로 오면 지금처럼 막는다.
        if (ref.isStored() && lesson.status() == SessionStatus.COMPLETED) {
            return lesson;
        }
        checkRecordable(tutoring, ref, lesson);
        return lesson;
    }

    // 회차를 찾는다. 없는 일정 · 회차 · 수업 날짜면 예외.
    private LessonSlot locate(Tutoring tutoring, LessonRef ref) {

        // 1. 일정 확인: findLesson은 '없는 일정'과 '수업 날짜 아님'을 모두 빈 값으로 주므로 404를 먼저 가른다.
        if (!ref.isStored() && !isOwnSchedule(tutoring, ref.scheduleId())) {
            throw new RecordException(RecordErrorCode.SCHEDULE_NOT_FOUND);
        }

        // 2. 회차 찾기: 없는 회차 · 다른 과외의 회차면 RECORD404_4, 일정의 수업 날짜가 아니면 RECORD400_1.
        return lessonCalendar.findLesson(tutoring, ref)
                .orElseThrow(() -> new RecordException(ref.isStored()
                        ? RecordErrorCode.SESSION_NOT_FOUND
                        : RecordErrorCode.SESSION_DATE_NOT_IN_SCHEDULE));
    }

    // 새로 기록할 수 있는 회차인지 확인한다. 기록 · 휴강한 회차, 저장 행을 일정으로 가리킨 경우, 정산된 날짜면 예외.
    private void checkRecordable(Tutoring tutoring, LessonRef ref, LessonSlot lesson) {

        // 3. 상태 검사: 기록할 수 있는 것은 예정(SCHEDULED) 회차뿐이다.
        if (lesson.status() == SessionStatus.COMPLETED) {
            throw new RecordException(RecordErrorCode.ALREADY_RECORDED);
        }
        if (lesson.status() == SessionStatus.CANCELED) {
            throw new RecordException(RecordErrorCode.ALREADY_CANCELED);
        }
        // 시간을 바꾼 정규 회차는 저장 행이 있으므로, 새 행을 만들지 않도록 sessionId로 다시 요청하게 한다.
        if (!ref.isStored() && lesson.isStored()) {
            throw new RecordException(RecordErrorCode.STORED_SESSION_REQUIRED);
        }

        // 4. 정산 검사
        checkNotSettled(tutoring, lesson.date());
    }

    // 마지막 정산 사이클의 마지막 인정 날짜까지는 기록할 수 없다 (휴강과 같은 기준). 추가 회차도 같은 기준이다.
    public void checkNotSettled(Tutoring tutoring, LocalDate date) {
        // 날짜 하나만 필요하므로 사이클 타임라인을 만들지 않고 집계 쿼리 한 번으로 구한다.
        boolean settled = sessionRepository.findLastSettledDates(List.of(tutoring.getId()), CycleStatus.SETTLED)
                .stream()
                .map(TutoringLastSettledDate::lastDate)
                .anyMatch(lastDate -> !date.isAfter(lastDate));
        if (settled) {
            throw new RecordException(RecordErrorCode.ALREADY_SETTLED);
        }
    }

    // 날짜로 고르는 기록(추가 회차 · 날짜로 열기)은 과외를 만든 날보다 앞일 수 없다. 앞이면 정산 월 · 기간이 그때로 잡힌다.
    public void checkNotBeforeStart(Tutoring tutoring, LocalDate date) {
        if (date.isBefore(tutoring.getCreatedAt().toLocalDate())) {
            throw new RecordException(RecordErrorCode.BEFORE_TUTORING_START);
        }
    }

    // [그 수업으로]: 정규 회차만 예정일 ±3일 안으로 옮길 수 있다. 보강은 원래 날짜(original_date)가 없어 옮기지 않는다.
    public void checkMovable(Tutoring tutoring, LessonSlot lesson, LocalDate recordDate) {
        long days = Math.abs(ChronoUnit.DAYS.between(lesson.date(), recordDate));
        if (lesson.sessionType() != SessionType.REGULAR || days > MAX_MOVE_DAYS) {
            throw new RecordException(RecordErrorCode.LESSON_NOT_MOVABLE);
        }
        // 예정일은 find에서 검사했고, 앞당긴 기록 날짜가 정산된 날짜일 수 있어 한 번 더 본다.
        checkNotSettled(tutoring, recordDate);
    }

    private boolean isOwnSchedule(Tutoring tutoring, Long scheduleId) {
        return tutoringScheduleRepository.findById(scheduleId)
                .filter(schedule -> schedule.getTutoring().getId().equals(tutoring.getId()))
                .isPresent();
    }
}
