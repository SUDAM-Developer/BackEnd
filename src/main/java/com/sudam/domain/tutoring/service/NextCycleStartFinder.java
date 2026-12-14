package com.sudam.domain.tutoring.service;

import com.sudam.domain.session.service.CycleTimeline;
import com.sudam.domain.session.service.LessonCalendar;
import com.sudam.domain.session.service.LessonSlot;
import com.sudam.domain.tutoring.entity.Tutoring;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

/**
 * 다음 사이클 첫 수업 예상일 (2.5.1 '다음 사이클(O월 O일)부터'). 일정 탭과 같은 예측 규칙
 * (남은 회차를 넘는 첫 예정 회차 = startsNewCycle)으로 찾는다. 기록 · 휴강에 따라 실제 날짜는 달라질 수 있다.
 */
@Component
@RequiredArgsConstructor
public class NextCycleStartFinder {

    // 정산 회차는 최대 20회라 주 1회 수업이어도 반년 안에 다음 사이클이 시작된다.
    private static final int SEARCH_WEEKS = 26;

    private final LessonCalendar lessonCalendar;
    private final Clock clock;

    /***
     * 함수 기능: 오늘부터 찾아 다음 사이클의 첫 예정 회차 날짜를 돌려준다. 일정이 없어 예측할 수 없으면 빈 값.
     */
    public Optional<LocalDate> find(Tutoring tutoring) {
        LocalDate today = LocalDate.now(clock);
        LocalDate until = today.plusWeeks(SEARCH_WEEKS);
        CycleTimeline timeline = lessonCalendar.timelines(List.of(tutoring), until).get(tutoring.getId());
        return lessonCalendar.lessonsOf(List.of(tutoring), today, until).stream()
                .filter(slot -> timeline.cycleOf(slot).startsNewCycle())
                .map(LessonSlot::date)
                .findFirst();
    }
}
