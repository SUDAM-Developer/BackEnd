package com.sudam.domain.session.service;

import com.sudam.domain.participant.enums.NotificationConsent;
import com.sudam.domain.participant.enums.ParticipantRole;
import com.sudam.domain.participant.repository.ParticipantRepository;
import com.sudam.domain.session.dto.response.TimeChangeOptionsResponse;
import com.sudam.domain.session.dto.response.TimeChangeResponse;
import com.sudam.domain.session.entity.Session;
import com.sudam.domain.session.entity.SessionTimeChange;
import com.sudam.domain.session.enums.SessionStatus;
import com.sudam.domain.session.enums.TimeChangeStatus;
import com.sudam.domain.session.exception.SessionException;
import com.sudam.domain.session.exception.code.SessionErrorCode;
import com.sudam.domain.session.repository.SessionRepository;
import com.sudam.domain.session.repository.SessionTimeChangeRepository;
import com.sudam.domain.share.enums.ShareKind;
import com.sudam.domain.share.enums.ShareSourceType;
import com.sudam.domain.share.service.LinkShareRecorder;
import com.sudam.domain.tutoring.entity.Tutoring;
import com.sudam.domain.tutoring.repository.TutoringRepository;
import com.sudam.domain.tutoring.repository.TutoringScheduleRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * 수업 시간 바꾸기 (5.2.4). 한 회차의 시작 시각만 바꾸고(길이 그대로) 학부모에게 카톡으로 알린다. 회차 수 · 정산에는 영향이 없다.
 *
 * <p>흐름 (ERD session_time_changes): 요청하면 REQUESTED만 남고 회차는 그대로다. 선생님이 카톡 공유 창으로 보낸 뒤
 * '보냈어요'(반영 API)를 받으면 검사를 다시 하고 회차에 반영한다(APPLIED). 공유 창을 닫으면 아무것도 바뀌지 않는다.
 */
@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class SessionTimeChangeService {

    private static final LocalTime EARLIEST_START = LocalTime.of(9, 0);
    private static final LocalTime LATEST_START = LocalTime.of(22, 0);
    private static final int STEP_MINUTES = 30;
    private static final DateTimeFormatter HH_MM = DateTimeFormatter.ofPattern("HH:mm");

    private final TutoringRepository tutoringRepository;
    private final TutoringScheduleRepository tutoringScheduleRepository;
    private final SessionRepository sessionRepository;
    private final SessionTimeChangeRepository timeChangeRepository;
    private final ParticipantRepository participantRepository;
    private final LessonCalendar lessonCalendar;
    private final LinkShareRecorder linkShareRecorder;
    private final Clock clock;

    /***
     * 함수 기능: 시간 바꾸기 시트의 시간 칩을 만든다 (T-35). 요청 검사와 같은 규칙으로 고를 수 있는 시각만 준다.
     * @throws SessionException 회차 없음(404_1) · 바꿀 수 없는 회차(409_4)
     */
    public TimeChangeOptionsResponse options(Long teacherId, Long tutoringId, LessonRef ref) {
        Tutoring tutoring = findOwnTutoring(teacherId, tutoringId);
        LessonSlot lesson = findLesson(tutoring, ref);
        LocalDateTime now = LocalDateTime.now(clock);
        checkChangeable(lesson, now);

        Duration length = Duration.between(lesson.startTime(), lesson.endTime());
        List<LessonSlot> others = otherLessonsOn(teacherId, lesson);
        List<String> options = new ArrayList<>();
        for (LocalTime start = EARLIEST_START; !start.isAfter(LATEST_START); start = start.plusMinutes(STEP_MINUTES)) {
            LocalTime end = start.plus(length);
            if (isSelectable(lesson, start, end, now) && !overlapsAny(others, start, end)) {
                options.add(start.format(HH_MM));
            }
        }
        return new TimeChangeOptionsResponse(lesson.date(), lesson.startTime(), lesson.endTime(),
                List.copyOf(options), hasAcceptedParent(tutoringId));
    }

    /***
     * 함수 기능: 시간 바꾸기를 요청한다 (REQUESTED). 회차는 아직 바뀌지 않는다. 같은 회차에 남은 요청은 대체(CANCELED)한다.
     * @throws SessionException 시각 형식(400_1) · 회차 없음(404_1) · 바꿀 수 없는 회차(409_4) · 겹침(409_5) · 학부모 없음(409_6)
     */
    @Transactional
    public TimeChangeResponse request(Long teacherId, Long tutoringId, LessonRef ref, LocalTime startTime) {
        // 같은 과외의 휴강 · 기록 · 보강과 한 줄로 세운다.
        Tutoring tutoring = tutoringRepository.findByIdForUpdate(tutoringId)
                .filter(found -> !found.isDeleted() && found.getTeacher().getId().equals(teacherId))
                .orElseThrow(() -> new SessionException(SessionErrorCode.SESSION_NOT_FOUND));
        LessonSlot lesson = findLesson(tutoring, ref);
        LocalTime endTime = validate(teacherId, tutoringId, lesson, startTime, LocalDateTime.now(clock));

        // 같은 회차에 아직 보내지 않은 요청이 있으면 새 요청으로 대체한다 (ERD).
        timeChangeRepository.findByStatusIn(List.of(tutoringId), TimeChangeStatus.REQUESTED, lesson.date(),
                        lesson.date()).stream()
                .filter(previous -> previous.isFor(lesson))
                .forEach(SessionTimeChange::cancel);

        SessionTimeChange change = timeChangeRepository.save(SessionTimeChange.request(tutoring, lesson,
                lesson.isStored() ? null : tutoringScheduleRepository.getReferenceById(lesson.scheduleId()),
                lesson.isStored() ? sessionRepository.getReferenceById(lesson.sessionId()) : null,
                startTime, endTime));
        log.info("[시간 변경 요청] tutoringId={}, timeChangeId={}", tutoringId, change.getId());
        return TimeChangeResponse.from(change);
    }

    /***
     * 함수 기능: '보냈어요'를 받아 회차에 반영한다 (APPLIED). 그사이 기록 · 휴강됐거나 다른 수업과 겹치게 됐으면
     *          반영하지 않고 요청을 CANCELED로 남긴 채 409를 낸다 (그래서 이 예외로는 롤백하지 않는다).
     *          카톡 공유 기록(TIME_CHANGE)은 보냄(선생님 확인)으로 바꾼다. 웹훅이 먼저 반영했으면 그 결과를 돌려준다.
     * @throws SessionException 요청 없음(404_2) · 취소됨(409_7) · 재검사 실패(409_4 · 409_5 · 409_6)
     */
    @Transactional(noRollbackFor = SessionException.class)
    public TimeChangeResponse apply(Long teacherId, Long timeChangeId) {
        SessionTimeChange change = timeChangeRepository.findWithTutoringById(timeChangeId)
                .filter(found -> found.getTutoring().getTeacher().getId().equals(teacherId))
                .orElseThrow(() -> new SessionException(SessionErrorCode.TIME_CHANGE_NOT_FOUND));
        if (change.getStatus() == TimeChangeStatus.APPLIED) {
            return TimeChangeResponse.from(change);
        }
        if (!change.isRequested()) {
            throw new SessionException(SessionErrorCode.TIME_CHANGE_NOT_REQUESTED);
        }
        applyRequested(teacherId, change);
        log.info("[시간 변경 적용] timeChangeId={}", timeChangeId);
        return TimeChangeResponse.from(change);
    }

    /***
     * 함수 기능: 카카오 웹훅으로 시간 변경 카톡을 보낸 것이 확인되면 회차에 반영한다 ([보냈어요]를 누르지 않은 경우).
     *          재검사에 걸리면 요청을 CANCELED로 남기고 예외를 내지 않는다 (웹훅 응답은 실패하면 안 된다).
     * @param timeChangeId 공유 기록의 sourceId
     */
    @Transactional
    public void applyBySent(Long timeChangeId) {
        timeChangeRepository.findWithTutoringById(timeChangeId)
                .filter(SessionTimeChange::isRequested)
                .ifPresent(change -> {
                    try {
                        applyRequested(change.getTutoring().getTeacher().getId(), change);
                        log.info("[시간 변경 적용] 웹훅 timeChangeId={}", timeChangeId);
                    } catch (SessionException e) {
                        log.warn("[시간 변경 적용] 웹훅 재검사 실패 timeChangeId={}, code={}", timeChangeId,
                                e.getErrorCode().getCode());
                    }
                });
    }

    // REQUESTED 요청을 다시 검사해 회차에 반영한다. 검사에 걸리면 요청을 취소하고 예외를 다시 던진다.
    private void applyRequested(Long teacherId, SessionTimeChange change) {
        Tutoring tutoring = tutoringRepository.findByIdForUpdate(change.getTutoring().getId())
                .filter(found -> !found.isDeleted())
                .orElseThrow(() -> new SessionException(SessionErrorCode.SESSION_NOT_FOUND));
        LocalDateTime now = LocalDateTime.now(clock);

        LessonSlot lesson;
        try {
            lesson = findLesson(tutoring, change.lessonRef());
            validate(teacherId, tutoring.getId(), lesson, change.getAfterStartTime(), now);
        } catch (SessionException e) {
            change.cancel();
            throw e;
        }

        Session session = lesson.isStored()
                ? sessionRepository.findById(lesson.sessionId()).orElseThrow()
                : sessionRepository.save(Session.scheduleTimeChangedRegular(tutoring,
                        tutoringScheduleRepository.getReferenceById(lesson.scheduleId()), lesson.originalDate(),
                        change.getAfterStartTime(), change.getAfterEndTime(), now));
        if (lesson.isStored()) {
            session.changeTime(change.getAfterStartTime(), change.getAfterEndTime(), now);
        }
        change.apply(session, now);
        linkShareRecorder.markSentByTeacher(ShareKind.TIME_CHANGE, ShareSourceType.TIME_CHANGE, change.getId(), now);
    }

    private Tutoring findOwnTutoring(Long teacherId, Long tutoringId) {
        return tutoringRepository.findById(tutoringId)
                .filter(found -> !found.isDeleted() && found.getTeacher().getId().equals(teacherId))
                .orElseThrow(() -> new SessionException(SessionErrorCode.SESSION_NOT_FOUND));
    }

    private LessonSlot findLesson(Tutoring tutoring, LessonRef ref) {
        return lessonCalendar.findLesson(tutoring, ref)
                .orElseThrow(() -> new SessionException(SessionErrorCode.SESSION_NOT_FOUND));
    }

    // 요청 · 반영 공통 검사. 통과하면 새 끝 시각(길이 그대로)을 돌려준다.
    private LocalTime validate(Long teacherId, Long tutoringId, LessonSlot lesson, LocalTime startTime,
                               LocalDateTime now) {
        checkChangeable(lesson, now);
        LocalTime endTime = startTime.plus(Duration.between(lesson.startTime(), lesson.endTime()));
        if (!isSelectable(lesson, startTime, endTime, now)) {
            throw new SessionException(SessionErrorCode.INVALID_CHANGE_TIME);
        }
        if (overlapsAny(otherLessonsOn(teacherId, lesson), startTime, endTime)) {
            throw new SessionException(SessionErrorCode.CHANGE_TIME_TAKEN);
        }
        if (!hasAcceptedParent(tutoringId)) {
            throw new SessionException(SessionErrorCode.NO_ACCEPTED_PARENT);
        }
        return endTime;
    }

    // 예정 회차만, 지난 날짜는 안 되고 오늘이면 아직 시작 전이어야 한다 (이미 지난 회차는 [조율]이 없다).
    private void checkChangeable(LessonSlot lesson, LocalDateTime now) {
        boolean changeable = lesson.status() == SessionStatus.SCHEDULED
                && lesson.startTime() != null && lesson.endTime() != null
                && !lesson.date().isBefore(now.toLocalDate())
                && (!lesson.date().equals(now.toLocalDate()) || lesson.startTime().isAfter(now.toLocalTime()));
        if (!changeable) {
            throw new SessionException(SessionErrorCode.NOT_CHANGEABLE_LESSON);
        }
    }

    // 09:00 ~ 22:00, 30분 단위, 지금 시각과 다르고, 자정을 넘기지 않고, 오늘이면 아직 지나지 않은 시각.
    private static boolean isSelectable(LessonSlot lesson, LocalTime start, LocalTime end, LocalDateTime now) {
        boolean onGrid = !start.isBefore(EARLIEST_START) && !start.isAfter(LATEST_START)
                && start.getMinute() % STEP_MINUTES == 0 && start.getSecond() == 0 && start.getNano() == 0;
        boolean future = !lesson.date().equals(now.toLocalDate()) || start.isAfter(now.toLocalTime());
        return onGrid && future && !start.equals(lesson.startTime()) && end.isAfter(start);
    }

    // 선생님의 그날 다른 수업 (휴강과 바꿀 회차 자신은 뺀다).
    private List<LessonSlot> otherLessonsOn(Long teacherId, LessonSlot lesson) {
        return lessonCalendar.findTeacherLessonsOn(teacherId, lesson.date()).stream()
                .filter(slot -> slot.status() != SessionStatus.CANCELED && !isSameLesson(slot, lesson))
                .toList();
    }

    private static boolean overlapsAny(List<LessonSlot> others, LocalTime start, LocalTime end) {
        return others.stream().anyMatch(slot -> slot.overlaps(start, end));
    }

    private boolean hasAcceptedParent(Long tutoringId) {
        return participantRepository.existsByTutoringIdAndRoleAndNotificationConsentAndRemovedAtIsNull(tutoringId,
                ParticipantRole.PARENT, NotificationConsent.AGREED);
    }

    private static boolean isSameLesson(LessonSlot slot, LessonSlot lesson) {
        if (lesson.isStored()) {
            return Objects.equals(slot.sessionId(), lesson.sessionId());
        }
        return !slot.isStored() && Objects.equals(slot.scheduleId(), lesson.scheduleId())
                && Objects.equals(slot.originalDate(), lesson.originalDate());
    }
}
