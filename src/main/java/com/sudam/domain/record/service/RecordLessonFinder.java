package com.sudam.domain.record.service;

import com.sudam.domain.cycle.enums.CycleStatus;
import com.sudam.domain.record.exception.RecordException;
import com.sudam.domain.record.exception.code.RecordErrorCode;
import com.sudam.domain.session.enums.SessionStatus;
import com.sudam.domain.session.repository.SessionRepository;
import com.sudam.domain.session.repository.TutoringLastSettledDate;
import com.sudam.domain.session.service.LessonCalendar;
import com.sudam.domain.session.service.LessonRef;
import com.sudam.domain.session.service.LessonSlot;
import com.sudam.domain.tutoring.entity.Tutoring;
import com.sudam.domain.tutoring.repository.TutoringScheduleRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.List;

// 기록할 회차 찾기.
@Component
@RequiredArgsConstructor
public class RecordLessonFinder {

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

        // 1. 일정 확인: findLesson은 '없는 일정'과 '수업 날짜 아님'을 모두 빈 값으로 주므로 404를 먼저 가른다.
        if (!ref.isStored() && !isOwnSchedule(tutoring, ref.scheduleId())) {
            throw new RecordException(RecordErrorCode.SCHEDULE_NOT_FOUND);
        }

        // 2. 회차 찾기: 없는 회차 · 다른 과외의 회차면 RECORD404_4, 일정의 수업 날짜가 아니면 RECORD400_1.
        LessonSlot lesson = lessonCalendar.findLesson(tutoring, ref)
                .orElseThrow(() -> new RecordException(ref.isStored()
                        ? RecordErrorCode.SESSION_NOT_FOUND
                        : RecordErrorCode.SESSION_DATE_NOT_IN_SCHEDULE));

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

        // 4. 정산 검사: 마지막 정산 사이클의 마지막 인정 날짜까지는 기록할 수 없다 (휴강과 같은 기준).
        //    날짜 하나만 필요하므로 사이클 타임라인을 만들지 않고 집계 쿼리 한 번으로 구한다.
        boolean settled = sessionRepository.findLastSettledDates(List.of(tutoring.getId()), CycleStatus.SETTLED)
                .stream()
                .map(TutoringLastSettledDate::lastDate)
                .anyMatch(lastDate -> !lesson.date().isAfter(lastDate));
        if (settled) {
            throw new RecordException(RecordErrorCode.ALREADY_SETTLED);
        }

        return lesson;
    }

    private boolean isOwnSchedule(Tutoring tutoring, Long scheduleId) {
        return tutoringScheduleRepository.findById(scheduleId)
                .filter(schedule -> schedule.getTutoring().getId().equals(tutoring.getId()))
                .isPresent();
    }
}
