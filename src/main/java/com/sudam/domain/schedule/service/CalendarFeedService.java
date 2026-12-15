package com.sudam.domain.schedule.service;

import com.sudam.domain.participant.entity.Participant;
import com.sudam.domain.participant.service.ParticipantLinkService;
import com.sudam.domain.schedule.entity.CalendarSubscription;
import com.sudam.domain.schedule.entity.TeacherEvent;
import com.sudam.domain.schedule.enums.CalendarOwnerType;
import com.sudam.domain.schedule.exception.ScheduleException;
import com.sudam.domain.schedule.exception.code.ScheduleErrorCode;
import com.sudam.domain.schedule.repository.CalendarSubscriptionRepository;
import com.sudam.domain.schedule.repository.TeacherEventRepository;
import com.sudam.domain.session.enums.SessionStatus;
import com.sudam.domain.session.enums.SessionType;
import com.sudam.domain.session.service.LessonCalendar;
import com.sudam.domain.session.service.LessonSlot;
import com.sudam.domain.tutoring.entity.Tutoring;
import com.sudam.domain.tutoring.enums.TutoringStatus;
import com.sudam.domain.tutoring.repository.TutoringRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 캘린더 구독 ICS 피드 (5.1.2 · 9.2.3). 캘린더 앱이 토큰 주소로 가져간다. 범위는 오늘 기준 과거 4주 ~ 미래 8주.
 * 선생님 피드: 진행 중 과외 전체의 수업 · 휴강 · 보강과 선생님 일정. 학부모 피드: 그 과외의 수업 · 휴강 · 보강과 공유한 일정.
 * 금액 · 메모는 넣지 않고, 학부모 피드에는 학생 이름도 넣지 않는다.
 */
@Service
@RequiredArgsConstructor
@Transactional
public class CalendarFeedService {

    static final int PAST_WEEKS = 4;
    static final int FUTURE_WEEKS = 8;
    private static final String UID_DOMAIN = "@sudam.app";

    private final CalendarSubscriptionRepository subscriptionRepository;
    private final TutoringRepository tutoringRepository;
    private final TeacherEventRepository eventRepository;
    private final LessonCalendar lessonCalendar;
    private final ParticipantLinkService participantLinkService;
    private final Clock clock;

    /***
     * 함수 기능: 토큰의 ICS 피드를 만든다. 가져간 시각을 남긴다.
     * @param token 구독 주소의 토큰
     * @return text/calendar 본문
     * @throws ScheduleException 없는 토큰 · 폐기된 토큰 · 학부모 링크가 닫힘 · 아직 지원하지 않는 주인(404_4)
     */
    public String feed(String token) {
        LocalDateTime now = LocalDateTime.now(clock);
        CalendarSubscription subscription = subscriptionRepository.findByToken(token)
                .filter(found -> !found.isRevoked())
                .filter(found -> isServable(found, now))
                .orElseThrow(() -> new ScheduleException(ScheduleErrorCode.CALENDAR_NOT_FOUND));
        subscription.markFetched(now);
        if (subscription.getOwnerType() == CalendarOwnerType.PARTICIPANT) {
            return parentFeed(subscription.getParticipant().getTutoring(), now);
        }
        return teacherFeed(subscription.getTeacher().getId(), now);
    }

    // 학부모 피드는 링크와 같이 닫힌다: 참여자 삭제 · 과외 삭제 · 링크 만료(종료 + 30일). 계획서(PLAN)는 아직 없다.
    private boolean isServable(CalendarSubscription subscription, LocalDateTime now) {
        return switch (subscription.getOwnerType()) {
            case TEACHER -> true;
            case PARTICIPANT -> participantLinkService.isOpenParentLink(subscription.getParticipant(), now);
            case PLAN -> false;
        };
    }

    // 선생님 피드: 진행 중 과외 전체 (종료한 과외는 아예 뺀다, ERD calendar_subscriptions).
    private String teacherFeed(Long teacherId, LocalDateTime now) {
        LocalDate today = now.toLocalDate();
        LocalDate from = today.minusWeeks(PAST_WEEKS);
        LocalDate to = today.plusWeeks(FUTURE_WEEKS);

        List<Tutoring> tutorings = tutoringRepository.findAllByTeacherIdAndStatusAndDeletedAtIsNullOrderById(teacherId,
                TutoringStatus.ACTIVE);
        Map<Long, Tutoring> tutoringById = tutorings.stream()
                .collect(Collectors.toMap(Tutoring::getId, Function.identity()));

        IcsWriter writer = new IcsWriter("수담 수업", IcsWriter.utc(clock.instant()));
        for (LessonSlot slot : lessonCalendar.lessonsOf(tutorings, from, to)) {
            if (slot.startTime() == null || slot.endTime() == null) {
                continue;
            }
            LocalDateTime start = slot.date().atTime(slot.startTime());
            writer.timed(lessonUid(slot), start, endOf(slot), lessonTitle(slot, tutoringById.get(slot.tutoringId())));
        }
        for (TeacherEvent event : eventRepository.findActiveIn(teacherId, from, to, null)) {
            writer.allDay("event-" + event.getId() + UID_DOMAIN, event.getEventDate(), eventTitle(event));
        }
        return writer.build();
    }

    // 학부모 피드: 이 과외 하나. 종료한 과외는 지금 이후 수업 · 일정을 뺀다 (ERD calendar_subscriptions).
    private String parentFeed(Tutoring tutoring, LocalDateTime now) {
        LocalDate today = now.toLocalDate();
        LocalDate from = today.minusWeeks(PAST_WEEKS);
        boolean ended = tutoring.getStatus() == TutoringStatus.ENDED;
        LocalDate to = ended ? today : today.plusWeeks(FUTURE_WEEKS);

        IcsWriter writer = new IcsWriter("수담 수업", IcsWriter.utc(clock.instant()));
        for (LessonSlot slot : lessonCalendar.lessonsOf(List.of(tutoring), from, to)) {
            if (slot.startTime() == null || slot.endTime() == null) {
                continue;
            }
            LocalDateTime start = slot.date().atTime(slot.startTime());
            if (ended && !start.isBefore(now)) {
                continue;
            }
            writer.timed(lessonUid(slot), start, endOf(slot), parentLessonTitle(slot, tutoring));
        }
        for (TeacherEvent event : eventRepository.findSharedIn(tutoring.getId(), from, to)) {
            if (ended && event.getEventDate().isAfter(today)) {
                continue;
            }
            writer.allDay("event-" + event.getId() + UID_DOMAIN, event.getEventDate(),
                    event.getCategory().getDisplayName());
        }
        return writer.build();
    }

    // 자정을 넘겨 끝나는 수업은 다음 날 종료로 적는다.
    private static LocalDateTime endOf(LessonSlot slot) {
        return slot.endTime().isAfter(slot.startTime())
                ? slot.date().atTime(slot.endTime())
                : slot.date().plusDays(1).atTime(slot.endTime());
    }

    // 정규 회차는 기록 전후로 같은 UID를 쓰게 (반복 일정, 원래 날짜)로 정한다. 그래야 캘린더 앱에서 일정이 겹치지 않는다.
    static String lessonUid(LessonSlot slot) {
        String key = slot.scheduleId() != null
                ? "r" + slot.scheduleId() + "-" + slot.originalDate()
                : "s" + slot.sessionId();
        return "lesson-" + slot.tutoringId() + "-" + key + UID_DOMAIN;
    }

    // '서아 영어 수업', 휴강은 '[휴강] …', 보강은 '[보강] …' (5.1.2).
    static String lessonTitle(LessonSlot slot, Tutoring tutoring) {
        String title = givenName(tutoring.getStudentName()) + " " + tutoring.subjectNames() + " 수업";
        if (slot.status() == SessionStatus.CANCELED) {
            return "[휴강] " + title;
        }
        if (slot.sessionType() == SessionType.MAKEUP) {
            return "[보강] " + title;
        }
        return title;
    }

    // 학부모 피드는 과목만: '영어 수업 (수담)'. 학생 이름은 넣지 않는다 (9.2.3).
    static String parentLessonTitle(LessonSlot slot, Tutoring tutoring) {
        String title = tutoring.subjectNames() + " 수업 (수담)";
        if (slot.status() == SessionStatus.CANCELED) {
            return "[휴강] " + title;
        }
        if (slot.sessionType() == SessionType.MAKEUP) {
            return "[보강] " + title;
        }
        return title;
    }

    // 종류만, 학생이 있으면 ' · 서아'. 메모는 넣지 않는다.
    static String eventTitle(TeacherEvent event) {
        String title = event.getCategory().getDisplayName();
        return event.getTutoring() == null ? title : title + " · " + givenName(event.getTutoring().getStudentName());
    }

    // 성을 뺀 이름 (ERD: 선생님 피드는 학생 이름(성 제외)). 두 글자 이하는 그대로 둔다.
    static String givenName(String fullName) {
        String name = fullName.strip();
        return name.codePointCount(0, name.length()) >= 3 ? name.substring(name.offsetByCodePoints(0, 1)) : name;
    }
}
