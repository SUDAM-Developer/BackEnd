package com.sudam.domain.makeup.service;

import com.sudam.domain.makeup.dto.request.CreateMakeupRequest.CandidateRequest;
import com.sudam.domain.makeup.dto.response.CreateMakeupResponse;
import com.sudam.domain.makeup.entity.MakeupCandidate;
import com.sudam.domain.makeup.entity.MakeupRequest;
import com.sudam.domain.makeup.exception.MakeupException;
import com.sudam.domain.makeup.exception.code.MakeupErrorCode;
import com.sudam.domain.makeup.repository.MakeupRequestRepository;
import com.sudam.domain.participant.repository.ParticipantRepository;
import com.sudam.domain.session.enums.CancelReason;
import com.sudam.domain.session.enums.SessionStatus;
import com.sudam.domain.session.repository.SessionRepository;
import com.sudam.domain.session.service.LessonCalendar;
import com.sudam.domain.session.service.LessonRef;
import com.sudam.domain.session.service.LessonSlot;
import com.sudam.domain.session.service.SessionCancelService;
import com.sudam.domain.share.repository.LinkShareRepository;
import com.sudam.domain.share.repository.MakeupShareSentAt;
import com.sudam.domain.share.service.message.ShareRecipientFinder;
import com.sudam.domain.tutoring.entity.Tutoring;
import com.sudam.domain.tutoring.repository.TutoringRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class MakeupRequestService {

    private static final LocalTime EARLIEST_START = LocalTime.of(9, 0);
    private static final LocalTime LATEST_START = LocalTime.of(22, 0);

    private final TutoringRepository tutoringRepository;
    private final SessionRepository sessionRepository;
    private final ParticipantRepository participantRepository;
    private final MakeupRequestRepository makeupRequestRepository;
    private final LessonCalendar lessonCalendar;
    private final SessionCancelService sessionCancelService;
    private final LinkShareRepository linkShareRepository;
    private final Clock clock;

    /***
     * 함수 기능: 선생님이 고른 후보로 보강 요청을 만든다. 휴강 전 회차면 같은 트랜잭션에서 '선생님 사정' 휴강도 저장한다.
     *          모든 검사를 휴강 저장 전에 하므로 검사가 실패하면 아무것도 저장되지 않는다.
     * @param teacherId 로그인한 선생님 (= users.id)
     * @param tutoringId 과외 ID
     * @param ref sessionId 또는 (scheduleId, originalDate)
     * @param candidates 후보 1~3개 (형식 검증을 마친 것)
     * @return 보강 요청 ID, 휴강한 회차 ID
     */
    @Transactional
    public CreateMakeupResponse create(Long teacherId, Long tutoringId, LessonRef ref,
                                       List<CandidateRequest> candidates) {
        // 1. 과외 조회: 없거나 삭제됐거나 다른 선생님의 과외면 MAKEUP404_1.
        Tutoring tutoring = tutoringRepository.findById(tutoringId)
                .filter(found -> !found.isDeleted() && found.getTeacher().getId().equals(teacherId))
                .orElseThrow(() -> new MakeupException(MakeupErrorCode.LESSON_NOT_FOUND));

        // 2. 회차 찾기: 없는 회차 · 다른 과외의 회차 · 일정에 없는 날짜면 MAKEUP404_1.
        LessonSlot lesson = lessonCalendar.findLesson(tutoring, ref)
                .orElseThrow(() -> new MakeupException(MakeupErrorCode.LESSON_NOT_FOUND));

        // 3. 대상 검사: 미인정 휴강이거나 오늘 이후 예정 회차만 받는다.
        LocalDate today = LocalDate.now(clock);
        boolean canceled = lesson.status() == SessionStatus.CANCELED;
        if (!isRequestable(lesson, canceled, today)) {
            throw new MakeupException(MakeupErrorCode.NOT_REQUESTABLE_LESSON);
        }

        // 4. 학부모 확인: 보강 날짜를 물어볼 학부모가 있어야 한다. 초대 수락 전이어도 된다 (링크를 열면 그때 수락된다).
        if (!hasReceivableParent(tutoringId)) {
            throw new MakeupException(MakeupErrorCode.NO_RECEIVABLE_PARENT);
        }

        // 5. 후보 검사: 날짜 · 시각 · 중복 · 다른 수업과 같은 시작 시각.
        validateCandidates(teacherId, lesson, candidates, today);

        // 6. 휴강: 휴강 전 회차면 선생님 사정(미인정)으로 휴강한다. 이미 휴강한 회차는 그대로 둔다.
        Long canceledSessionId = canceled
                ? lesson.sessionId()
                : sessionCancelService.cancel(teacherId, tutoringId, ref, CancelReason.TEACHER).sessionId();

        // 7. 저장: 후보마다 휴강한 회차의 수업 길이로 종료 시각을 정한다.
        MakeupRequest request = makeupRequestRepository.save(MakeupRequest.send(
                sessionRepository.getReferenceById(canceledSessionId), toCandidates(lesson, candidates),
                LocalDateTime.now(clock)));

        log.info("[보강 요청] tutoringId={}, makeupRequestId={}, canceledSessionId={}",
                tutoringId, request.getId(), canceledSessionId);
        return new CreateMakeupResponse(request.getId(), canceledSessionId);
    }

    // '보강 답변 확인' 대상인 보강 요청에 새 후보를 보낸다. 카톡 공유는 같은 요청 ID로 다시 부른다.
    @Transactional
    public void resend(Long teacherId, Long tutoringId, Long makeupRequestId, List<CandidateRequest> candidates) {
        // 1. 요청 조회: 없거나 삭제된 과외 · 다른 과외 · 남의 과외 요청이면 MAKEUP404_2.
        //    학부모 답변 · 다른 다시 보내기와 겹쳐도 덮어쓰지 않도록 요청 행을 먼저 잠근다.
        makeupRequestRepository.findByIdForUpdate(makeupRequestId);
        MakeupRequest request = makeupRequestRepository.findWithTutoringById(makeupRequestId)
                .filter(found -> isOwnTutoring(found.getCanceledSession().getTutoring(), teacherId, tutoringId))
                .orElseThrow(() -> new MakeupException(MakeupErrorCode.MAKEUP_REQUEST_NOT_FOUND));

        // 2. 휴강 회차: 종료한 과외는 회차를 찾지 않으므로 MAKEUP404_1.
        LessonSlot lesson = lessonCalendar.findLesson(request.getCanceledSession().getTutoring(),
                        LessonRef.ofSession(request.getCanceledSession().getId()))
                .orElseThrow(() -> new MakeupException(MakeupErrorCode.LESSON_NOT_FOUND));

        // 3. 후보 검사: 보강 요청 보내기와 같은 규칙.
        LocalDateTime now = LocalDateTime.now(clock);
        validateCandidates(teacherId, lesson, candidates, now.toLocalDate());

        // 4. 교체: '보강 답변 확인' 대상(다른 날짜 요청 · 후보 모두 지남 · 카톡 48시간 무응답)인지는 엔티티가 검사한다.
        LocalDateTime lastSharedAt = linkShareRepository.findLastMakeupSentAt(List.of(makeupRequestId)).stream()
                .findFirst()
                .map(MakeupShareSentAt::sentAt)
                .orElse(null);
        request.resend(toCandidates(lesson, candidates), now, lastSharedAt);
        log.info("[보강 후보 다시 보냄] makeupRequestId={}, candidateCount={}", makeupRequestId, candidates.size());
    }

    // 후보마다 휴강한 회차의 수업 길이로 종료 시각을 정한다.
    private static List<MakeupCandidate> toCandidates(LessonSlot lesson, List<CandidateRequest> candidates) {
        Duration length = Duration.between(lesson.startTime(), lesson.endTime());
        return candidates.stream()
                .map(candidate -> MakeupCandidate.of(candidate.date(), candidate.startTime(), length))
                .toList();
    }

    private static boolean isOwnTutoring(Tutoring tutoring, Long teacherId, Long tutoringId) {
        return !tutoring.isDeleted() && tutoring.getId().equals(tutoringId)
                && tutoring.getTeacher().getId().equals(teacherId);
    }

    // 휴강한 회차는 미인정이고 요청이 없을 때만, 휴강 전 회차는 기록 전이고 오늘 이후일 때만 받는다.
    // 카톡을 받을 수 있는 학부모가 있는지. 초대 수락 전이어도 받을 수 있다 (3차 QA). 공유 정보 생성(POST /shares)과 같은 기준이다.
    private boolean hasReceivableParent(Long tutoringId) {
        return participantRepository.findShareableParents(List.of(tutoringId)).stream()
                .anyMatch(ShareRecipientFinder::canReceive);
    }

    private boolean isRequestable(LessonSlot lesson, boolean canceled, LocalDate today) {
        if (canceled) {
            return !Boolean.TRUE.equals(lesson.isRecognized())
                    && !makeupRequestRepository.existsByCanceledSessionId(lesson.sessionId());
        }
        return lesson.status() == SessionStatus.SCHEDULED && !lesson.date().isBefore(today);
    }

    private void validateCandidates(Long teacherId, LessonSlot lesson, List<CandidateRequest> candidates,
                                    LocalDate today) {
        Set<CandidateRequest> seen = new HashSet<>();
        for (CandidateRequest candidate : candidates) {
            // 날짜는 내일부터 고를 수 있다.
            if (!candidate.date().isAfter(today)) {
                throw new MakeupException(MakeupErrorCode.PAST_CANDIDATE_DATE);
            }
            // 09:00 ~ 22:00 사이와 30분 단위여야 한다.
            if (!isSelectableTime(candidate.startTime())) {
                throw new MakeupException(MakeupErrorCode.INVALID_CANDIDATE_TIME);
            }
            // 중복되는 후보가 존재하면 안된다.
            if (!seen.add(candidate)) {
                throw new MakeupException(MakeupErrorCode.DUPLICATE_CANDIDATE);
            }
            // 선생님의 모든 과외 수업(예정 회차 포함) 중 휴강과 보강할 회차 자신은 빼고 시작 시각만 비교한다 (ERD 5.2.2).
            boolean taken = lessonCalendar.findTeacherLessonsOn(teacherId, candidate.date()).stream()
                    .filter(slot -> slot.status() != SessionStatus.CANCELED && !isSameLesson(slot, lesson))
                    .anyMatch(slot -> candidate.startTime().equals(slot.startTime()));
            if (taken) {
                throw new MakeupException(MakeupErrorCode.CANDIDATE_TIME_TAKEN);
            }
        }
    }

    // 09:00 ~ 22:00, 30분 단위
    private static boolean isSelectableTime(LocalTime time) {
        return !time.isBefore(EARLIEST_START) && !time.isAfter(LATEST_START)
                && time.getMinute() % 30 == 0 && time.getSecond() == 0 && time.getNano() == 0;
    }

    private static boolean isSameLesson(LessonSlot slot, LessonSlot lesson) {
        if (lesson.isStored()) {
            return Objects.equals(slot.sessionId(), lesson.sessionId());
        }
        return !slot.isStored() && Objects.equals(slot.scheduleId(), lesson.scheduleId())
                && Objects.equals(slot.originalDate(), lesson.originalDate());
    }
}
