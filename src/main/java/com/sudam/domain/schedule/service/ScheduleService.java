package com.sudam.domain.schedule.service;

import com.sudam.domain.makeup.entity.MakeupRequest;
import com.sudam.domain.makeup.repository.MakeupRequestRepository;
import com.sudam.domain.participant.enums.NotificationConsent;
import com.sudam.domain.participant.repository.ParticipantRepository;
import com.sudam.domain.record.repository.SessionRecordRepository;
import com.sudam.domain.schedule.dto.response.DailyScheduleResponse;
import com.sudam.domain.schedule.dto.response.MonthlyScheduleResponse;
import com.sudam.domain.schedule.dto.response.TeacherEventResponse;
import com.sudam.domain.schedule.entity.TeacherEvent;
import com.sudam.domain.schedule.enums.EventCategory;
import com.sudam.domain.schedule.enums.LessonAction;
import com.sudam.domain.schedule.exception.ScheduleException;
import com.sudam.domain.schedule.exception.code.ScheduleErrorCode;
import com.sudam.domain.schedule.repository.TeacherEventRepository;
import com.sudam.domain.session.entity.Session;
import com.sudam.domain.session.entity.SessionTimeChange;
import com.sudam.domain.session.enums.CancelReason;
import com.sudam.domain.session.enums.SessionStatus;
import com.sudam.domain.session.enums.SessionType;
import com.sudam.domain.session.enums.TimeChangeStatus;
import com.sudam.domain.session.repository.SessionRepository;
import com.sudam.domain.session.repository.SessionTimeChangeRepository;
import com.sudam.domain.session.service.CycleTimeline;
import com.sudam.domain.session.service.LessonCalendar;
import com.sudam.domain.session.service.LessonSlot;
import com.sudam.domain.share.repository.LinkShareRepository;
import com.sudam.domain.share.repository.MakeupShareSentAt;
import com.sudam.domain.tutoring.entity.Tutoring;
import com.sudam.domain.tutoring.entity.TutoringSchedule;
import com.sudam.domain.tutoring.enums.TutoringStatus;
import com.sudam.domain.tutoring.repository.TutoringRepository;
import com.sudam.domain.tutoring.repository.TutoringScheduleRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * 일정 탭 조회 (5.1.1). 회차는 모두 공통 예정 회차 계산기({@link LessonCalendar})로 만들고 여기서는 화면 모양으로 조립만 한다.
 * 과외 수와 상관없이 쿼리 수가 일정하다 — 계산기가 과외 id IN으로 묶어 읽고, 기록 여부 · 휴강 사유 · 보강 요청도 회차 id IN으로 확인한다.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ScheduleService {

    // daily '다가오는 수업'을 찾는 범위와 건수 (5.1.1 처리 규칙 5).
    private static final int UPCOMING_WEEKS = 8;
    private static final int UPCOMING_LIMIT = 3;
    // 달력 칸에 그리는 일정 네모 수 (5.1.1).
    private static final int EVENT_CATEGORY_LIMIT = 2;
    private static final Comparator<TutoringSchedule> REGULAR_SCHEDULE_ORDER = Comparator
            .comparing(TutoringSchedule::getDayOfWeek)
            .thenComparing(TutoringSchedule::getStartTime);

    private final TutoringRepository tutoringRepository;
    private final LessonCalendar lessonCalendar;
    private final SessionRecordRepository sessionRecordRepository;
    private final TutoringScheduleRepository tutoringScheduleRepository;
    private final TeacherEventRepository eventRepository;
    private final ParticipantRepository participantRepository;
    private final SessionTimeChangeRepository timeChangeRepository;
    private final SessionRepository sessionRepository;
    private final MakeupRequestRepository makeupRequestRepository;
    private final LinkShareRepository linkShareRepository;
    private final Clock clock;

    /***
     * 함수 기능: 한 달 달력의 수업 점 · 학생 범례를 만든다. 종료한 과외는 지난 기록 · 휴강만 달력에 남기고 범례에서 뺀다.
     *          삭제한 과외는 달력과 범례에서 모두 뺀다.
     * @param teacherId 선생님 ID
     * @param yearMonth 요청한 달
     * @return 수업이 있는 날만 날짜순으로 담은 달력
     */
    public MonthlyScheduleResponse monthly(Long teacherId, YearMonth yearMonth) {
        LocalDate from = yearMonth.atDay(1);
        LocalDate to = yearMonth.atEndOfMonth();
        List<Tutoring> tutorings = scheduleTutoringsOf(teacherId);
        Map<Long, Tutoring> tutoringById = tutorings.stream()
                .collect(Collectors.toMap(Tutoring::getId, Function.identity()));
        List<LessonSlot> slots = lessonCalendar.lessonsOf(tutorings, from, to).stream()
                .filter(slot -> isVisible(slot, tutoringById))
                .toList();

        // 계산기 결과가 이미 날짜 → 시작 시각순이라 날짜로 묶기만 하면 점 순서가 유지된다.
        Map<LocalDate, List<MonthlyScheduleResponse.Lesson>> lessonsByDate = slots.stream()
                .collect(Collectors.groupingBy(LessonSlot::date, TreeMap::new, Collectors.mapping(
                        slot -> new MonthlyScheduleResponse.Lesson(slot.tutoringId(),
                                slot.status() == SessionStatus.CANCELED, slot.sessionType() == SessionType.MAKEUP),
                        Collectors.toList())));
        // 일정 네모: 그날 종류를 등록순으로 중복 없이 2개까지.
        Map<LocalDate, List<EventCategory>> categoriesByDate = eventRepository.findActiveIn(teacherId, from, to, null)
                .stream()
                .collect(Collectors.groupingBy(TeacherEvent::getEventDate, TreeMap::new, Collectors.collectingAndThen(
                        Collectors.mapping(TeacherEvent::getCategory, Collectors.toCollection(LinkedHashSet::new)),
                        categories -> categories.stream().limit(EVENT_CATEGORY_LIMIT).toList())));

        TreeSet<LocalDate> dates = new TreeSet<>(lessonsByDate.keySet());
        dates.addAll(categoriesByDate.keySet());
        List<MonthlyScheduleResponse.Day> days = dates.stream()
                .map(date -> {
                    List<MonthlyScheduleResponse.Lesson> lessons = lessonsByDate.getOrDefault(date, List.of());
                    return new MonthlyScheduleResponse.Day(date, List.copyOf(lessons), lessons.size(),
                            categoriesByDate.getOrDefault(date, List.of()));
                })
                .toList();

        // 범례는 학생 색 순서 · 일정 추가 칩에도 쓰여 수업 중 과외만 둔다.
        List<Tutoring> activeTutorings = tutorings.stream()
                .filter(tutoring -> tutoring.getStatus() == TutoringStatus.ACTIVE)
                .toList();
        // hasParentLink: 초대를 수락한 학부모가 있어 '학부모 링크에도 보이기'를 켤 수 있는지 (TeacherEventService와 같은 기준).
        Set<Long> linkedTutoringIds = activeTutorings.isEmpty() ? Set.of() : participantRepository
                .findShareableParents(activeTutorings.stream().map(Tutoring::getId).toList()).stream()
                .filter(parent -> parent.getNotificationConsent() == NotificationConsent.AGREED)
                .map(parent -> parent.getTutoring().getId())
                .collect(Collectors.toSet());
        List<MonthlyScheduleResponse.Student> students = activeTutorings.stream()
                .map(tutoring -> new MonthlyScheduleResponse.Student(tutoring.getId(), tutoring.getStudentName(),
                        linkedTutoringIds.contains(tutoring.getId())))
                .toList();
        return new MonthlyScheduleResponse(yearMonth, LocalDate.now(clock), students, days);
    }

    /***
     * 함수 기능: 그날 수업 목록과, 오늘이면 내일부터 다가오는 수업 3건을 만든다.
     * @param teacherId 선생님 ID
     * @param date 고른 날짜. null이면 오늘
     * @param tutoringId 한 과외만 볼 때. null이면 삭제하지 않은 과외 전체 (종료한 과외는 지난 기록 · 휴강만)
     * @return 그날 일정 · 수업 · 다가오는 수업
     * @throws ScheduleException tutoringId가 내 과외가 아니거나 삭제한 경우 (SCHEDULE404_1)
     */
    public DailyScheduleResponse daily(Long teacherId, LocalDate date, Long tutoringId) {
        LocalDateTime now = LocalDateTime.now(clock);
        LocalDate today = now.toLocalDate();
        LocalDate target = date == null ? today : date;
        boolean isToday = target.equals(today);
        List<Tutoring> tutorings = targetTutorings(teacherId, tutoringId);
        Map<Long, Tutoring> tutoringById = tutorings.stream()
                .collect(Collectors.toMap(Tutoring::getId, Function.identity()));

        // 오늘이면 그날 회차와 다가오는 수업을 한 번의 계산으로 함께 만든다.
        LocalDate until = isToday ? today.plusWeeks(UPCOMING_WEEKS) : target;
        List<LessonSlot> slots = lessonCalendar.lessonsOf(tutorings, target, until).stream()
                .filter(slot -> isVisible(slot, tutoringById))
                .toList();
        List<LessonSlot> daySlots = slots.stream().filter(slot -> slot.date().equals(target)).toList();
        List<LessonSlot> upcomingSlots = isToday
                ? slots.stream().filter(slot -> slot.date().isAfter(today)).limit(UPCOMING_LIMIT).toList()
                : List.of();

        // 지난 날짜면 예측할 미래 회차가 없으니 오늘까지만 타임라인을 만든다.
        Map<Long, CycleTimeline> timelines = lessonCalendar.timelines(tutorings, until.isBefore(today) ? today : until);
        Set<Long> recorded = recordedSessionIds(Stream.concat(daySlots.stream(), upcomingSlots.stream()));
        Map<Long, List<TutoringSchedule>> schedules =
                regularSchedulesOf(Stream.concat(daySlots.stream(), upcomingSlots.stream()), target, until);
        // 반영 전 시간 바꾸기 요청 ('시간 바꾸기 요청 중'). 과외 수와 상관없이 한 번에 읽는다.
        List<SessionTimeChange> pendingChanges = tutorings.isEmpty() ? List.of() : timeChangeRepository
                .findByStatusIn(tutoringById.keySet(), TimeChangeStatus.REQUESTED, target, until);
        CanceledDetails canceled = canceledDetailsOf(Stream.concat(daySlots.stream(), upcomingSlots.stream()), now);
        Function<LessonSlot, DailyScheduleResponse.Lesson> toLesson = slot -> toLesson(slot,
                tutoringById.get(slot.tutoringId()), timelines.get(slot.tutoringId()), recorded,
                schedules.getOrDefault(slot.tutoringId(), List.of()), today,
                pendingChanges.stream().anyMatch(change -> change.isFor(slot)), canceled);

        List<TeacherEventResponse> events = eventRepository.findActiveIn(teacherId, target, target, tutoringId)
                .stream().map(TeacherEventResponse::from).toList();
        return new DailyScheduleResponse(target, isToday, events,
                daySlots.stream().map(toLesson).toList(),
                upcomingSlots.stream().map(toLesson).toList());
    }

    /***
     * 함수 기능: 회차 카드 오른쪽 버튼을 정한다 (5.1.1 처리 규칙 4).
     *          지난 회차에는 [조율]이 없고, 정산이 끝난 날짜의 미기록 회차는 계산기가 만들지 않는다.
     * @param slot 회차
     * @param hasRecord 기록이 있는지
     * @param today 오늘
     * @return 기록됨 · 휴강 · 보강은 NONE, 오늘 · 지난 미기록 정규는 RECORD, 앞으로의 정규 예정은 ADJUST
     */
    static LessonAction actionOf(LessonSlot slot, boolean hasRecord, LocalDate today) {
        if (hasRecord || slot.status() != SessionStatus.SCHEDULED || slot.sessionType() != SessionType.REGULAR) {
            return LessonAction.NONE;
        }
        return slot.date().isAfter(today) ? LessonAction.ADJUST : LessonAction.RECORD;
    }

    private DailyScheduleResponse.Lesson toLesson(LessonSlot slot, Tutoring tutoring, CycleTimeline timeline,
                                                  Set<Long> recorded, List<TutoringSchedule> schedules,
                                                  LocalDate today, boolean pendingTimeChange,
                                                  CanceledDetails canceled) {
        boolean hasRecord = slot.isStored() && recorded.contains(slot.sessionId());
        // 다가오는 수업은 몇 주 뒤일 수 있어서, 학년 · 정규 일정은 고른 날짜가 아니라 그 카드의 날짜로 정한다.
        List<DailyScheduleResponse.RegularSchedule> regularSchedules = schedules.stream()
                .filter(schedule -> schedule.isEffectiveOn(slot.date()))
                .map(DailyScheduleResponse.RegularSchedule::from)
                .toList();
        return DailyScheduleResponse.Lesson.of(slot, tutoring, timeline.cycleOf(slot), regularSchedules, hasRecord,
                actionOf(slot, hasRecord, today), pendingTimeChange,
                canceled.reasonOf(slot), canceled.makeupOf(slot));
    }

    /***
     * 함수 기능: 카드에 나오는 저장된 휴강 회차의 사유와 보강 요청을 회차 id로 묶어 읽는다.
     *          휴강 회차 수와 상관없이 회차 · 보강 요청을 한 번씩 읽고, 휴강 카드가 없으면 읽지 않는다.
     * @param slots 카드에 나오는 회차
     * @param now   서버 현재 시각 (보강 후보 만료 판단)
     * @return 휴강 회차 id → 사유, 휴강 회차 id → 보강 표시
     */
    private CanceledDetails canceledDetailsOf(Stream<LessonSlot> slots, LocalDateTime now) {
        Set<Long> canceledIds = slots
                .filter(slot -> slot.isStored() && slot.status() == SessionStatus.CANCELED)
                .map(LessonSlot::sessionId)
                .collect(Collectors.toSet());
        if (canceledIds.isEmpty()) {
            return CanceledDetails.EMPTY;
        }
        // toMap은 null 값을 받지 않아 사유가 없는 행(사유 컬럼 전에 저장한 휴강)은 뺀다.
        Map<Long, CancelReason> reasons = sessionRepository.findAllById(canceledIds).stream()
                .filter(session -> session.getCancelReason() != null)
                .collect(Collectors.toMap(Session::getId, Session::getCancelReason));
        List<MakeupRequest> requests = makeupRequestRepository.findAllByCanceledSessionIdIn(canceledIds);
        Map<Long, LocalDateTime> lastSharedAt = requests.isEmpty() ? Map.of() : linkShareRepository
                .findLastMakeupSentAt(requests.stream().map(MakeupRequest::getId).toList()).stream()
                .collect(Collectors.toMap(MakeupShareSentAt::makeupRequestId, MakeupShareSentAt::sentAt));
        Map<Long, DailyScheduleResponse.Makeup> makeups = requests.stream()
                .collect(Collectors.toMap(request -> request.getCanceledSession().getId(),
                        request -> DailyScheduleResponse.Makeup.of(request, now, lastSharedAt.get(request.getId()))));
        return new CanceledDetails(reasons, makeups);
    }

    // 휴강 카드의 사유 · 보강 표시. 휴강 회차 id로 찾는다.
    private record CanceledDetails(Map<Long, CancelReason> reasons, Map<Long, DailyScheduleResponse.Makeup> makeups) {

        private static final CanceledDetails EMPTY = new CanceledDetails(Map.of(), Map.of());

        // 저장 전 회차는 sessionId가 null이라 찾지 않는다 (Map.of는 null 키 조회를 허용하지 않는다).
        CancelReason reasonOf(LessonSlot slot) {
            return slot.isStored() ? reasons.get(slot.sessionId()) : null;
        }

        DailyScheduleResponse.Makeup makeupOf(LessonSlot slot) {
            return slot.isStored() ? makeups.get(slot.sessionId()) : null;
        }
    }

    // 카드에 나오는 과외의 조회 기간 정규 일정을 한 번에 읽어 과외별로 묶는다 (요일 → 시작 시각순). 카드가 없으면 읽지 않는다.
    private Map<Long, List<TutoringSchedule>> regularSchedulesOf(Stream<LessonSlot> slots, LocalDate from,
                                                                 LocalDate to) {
        Set<Long> tutoringIds = slots.map(LessonSlot::tutoringId).collect(Collectors.toSet());
        if (tutoringIds.isEmpty()) {
            return Map.of();
        }
        return tutoringScheduleRepository.findEffectiveIn(tutoringIds, from, to).stream()
                .sorted(REGULAR_SCHEDULE_ORDER)
                .collect(Collectors.groupingBy(schedule -> schedule.getTutoring().getId(), Collectors.toList()));
    }

    private List<Tutoring> targetTutorings(Long teacherId, Long tutoringId) {
        List<Tutoring> tutorings = scheduleTutoringsOf(teacherId);
        if (tutoringId == null) {
            return tutorings;
        }
        return List.of(tutorings.stream()
                .filter(tutoring -> tutoring.getId().equals(tutoringId))
                .findFirst()
                .orElseThrow(() -> new ScheduleException(ScheduleErrorCode.TUTORING_NOT_FOUND)));
    }

    // 종료한 과외도 지난 기록을 보여 주려고 함께 읽는다. 삭제한 과외는 뺀다.
    private List<Tutoring> scheduleTutoringsOf(Long teacherId) {
        return tutoringRepository.findAllByTeacherIdAndDeletedAtIsNullOrderById(teacherId);
    }

    // 종료한 과외는 종료일까지의 기록 · 휴강(저장 회차)만 보인다. 종료 전에 미리 잡아 둔 종료일 뒤 휴강은 숨긴다.
    private static boolean isVisible(LessonSlot slot, Map<Long, Tutoring> tutoringById) {
        Tutoring tutoring = tutoringById.get(slot.tutoringId());
        if (tutoring.getStatus() == TutoringStatus.ACTIVE) {
            return true;
        }
        return slot.isStored() && !slot.date().isAfter(tutoring.getEndedAt().toLocalDate());
    }

    private Set<Long> recordedSessionIds(Stream<LessonSlot> slots) {
        Set<Long> storedIds = slots.filter(LessonSlot::isStored).map(LessonSlot::sessionId)
                .collect(Collectors.toSet());
        return storedIds.isEmpty() ? Set.of() : sessionRecordRepository.findRecordedSessionIds(storedIds);
    }
}
