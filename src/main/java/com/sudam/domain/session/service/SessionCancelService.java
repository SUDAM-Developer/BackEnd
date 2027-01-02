package com.sudam.domain.session.service;

import com.sudam.domain.cycle.entity.Cycle;
import com.sudam.domain.cycle.enums.CycleStatus;
import com.sudam.domain.cycle.repository.CycleRepository;
import com.sudam.domain.participant.repository.ParticipantRepository;
import com.sudam.domain.record.exception.RecordException;
import com.sudam.domain.record.exception.code.RecordErrorCode;
import com.sudam.domain.session.dto.response.CancelSessionResponse;
import com.sudam.domain.session.entity.Session;
import com.sudam.domain.session.enums.CancelReason;
import com.sudam.domain.session.enums.SessionStatus;
import com.sudam.domain.session.exception.SessionException;
import com.sudam.domain.session.exception.code.SessionErrorCode;
import com.sudam.domain.session.repository.SessionRepository;
import com.sudam.domain.settlement.dto.SettlementResult;
import com.sudam.domain.settlement.service.SettlementService;
import com.sudam.domain.share.service.message.ShareRecipientFinder;
import com.sudam.domain.tutoring.entity.Tutoring;
import com.sudam.domain.tutoring.entity.TutoringPolicies;
import com.sudam.domain.tutoring.entity.TutoringPolicy;
import com.sudam.domain.tutoring.repository.TutoringPolicyRepository;
import com.sudam.domain.tutoring.repository.TutoringRepository;
import com.sudam.domain.tutoring.repository.TutoringScheduleRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;

@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class SessionCancelService {

    private final TutoringRepository tutoringRepository;
    private final TutoringScheduleRepository tutoringScheduleRepository;
    private final TutoringPolicyRepository tutoringPolicyRepository;
    private final CycleRepository cycleRepository;
    private final SessionRepository sessionRepository;
    private final ParticipantRepository participantRepository;
    private final LessonCalendar lessonCalendar;
    private final SettlementService settlementService;
    private final Clock clock;

    /***
     * 함수 기능: 회차 하나를 휴강으로 저장한다. 저장 전 정규 회차면 CANCELED 행을 만들고, 저장된 예정 회차면 그 행을 바꾼다.
     *          회차인정 휴강이면 진행 중 사이클에 넣고, 정산 회차에 닿으면 같은 트랜잭션에서 정산한다.
     * @param teacherId 로그인한 선생님 (= users.id)
     * @param tutoringId 과외 ID
     * @param ref sessionId 또는 (scheduleId, originalDate)
     * @param reason 휴강 사유
     * @return 휴강 완료 화면 정보
     */
    @Transactional
    public CancelSessionResponse cancel(Long teacherId, Long tutoringId, LessonRef ref, CancelReason reason) {
        // 1. 과외 조회: 없거나 삭제됐거나 다른 선생님의 과외면 RECORD404_1.
        Tutoring tutoring = tutoringRepository.findById(tutoringId)
                .filter(found -> !found.isDeleted() && found.getTeacher().getId().equals(teacherId))
                .orElseThrow(() -> new RecordException(RecordErrorCode.TUTORING_NOT_FOUND));

        // 2. 회차 찾기: 없는 회차 · 다른 과외의 회차 · 일정에 없는 날짜면 SESSION404_1.
        LessonSlot lesson = lessonCalendar.findLesson(tutoring, ref)
                .orElseThrow(() -> new SessionException(SessionErrorCode.SESSION_NOT_FOUND));

        // 3. 상태 검사: 휴강할 수 있는 것은 예정 회차(저장 전 · 보강 · 시간 변경)뿐이다.
        if (lesson.status() == SessionStatus.COMPLETED) {
            throw new SessionException(SessionErrorCode.ALREADY_RECORDED);
        }
        if (lesson.status() == SessionStatus.CANCELED) {
            throw new SessionException(SessionErrorCode.ALREADY_CANCELED);
        }

        // 4. 정산 검사: 마지막 정산 사이클의 마지막 인정 날짜까지는 휴강할 수 없다.
        CycleTimeline timeline = lessonCalendar.timelines(List.of(tutoring)).get(tutoringId);
        if (timeline.lastSettledDate().filter(settled -> !lesson.date().isAfter(settled)).isPresent()) {
            throw new SessionException(SessionErrorCode.ALREADY_SETTLED);
        }

        // 5. 인정 여부: 학생 당일 취소이고 진행 중 사이클 정책이 '인정'일 때만 인정 회차다.
        boolean recognized = (reason == CancelReason.STUDENT_SAME_DAY) && isSameDayCancelRecognized(tutoringId,
                timeline.currentCycleNo());

        // 6. 사이클: 인정 휴강만 진행 중 사이클에 넣는다. 미인정 휴강의 소속은 날짜로 계산하므로 NULL이다.
        Cycle cycle = recognized
                ? cycleRepository.findByTutoringIdAndStatus(tutoringId, CycleStatus.IN_PROGRESS)
                .orElseThrow(() -> new RecordException(RecordErrorCode.NO_IN_PROGRESS_CYCLE))
                : null;

        // 7. 저장: 저장 전 회차는 휴강 행을 만들고, 저장된 예정 회차는 그 행을 휴강으로 바꾼다.
        LocalDateTime now = LocalDateTime.now(clock);
        Session session;
        if (lesson.isStored()) {
            session = sessionRepository.findById(lesson.sessionId())
                    .orElseThrow(() -> new SessionException(SessionErrorCode.SESSION_NOT_FOUND));
            session.cancel(cycle, reason, recognized, now);
        } else {
            session = sessionRepository.save(Session.cancelRegular(tutoring, cycle,
                    tutoringScheduleRepository.getReferenceById(lesson.scheduleId()), lesson.originalDate(),
                    reason, recognized, now));
        }

        // 8. 정산: 인정 휴강만 인정 회차를 늘리므로 그때만 정산을 확인한다.
        SettlementResult settlement = recognized
                ? settlementService.settleIfReached(tutoringId)
                : SettlementResult.notSettled();

        // 9. [보강 조율하기]: 미인정 휴강이고 카톡을 받을 수 있는 학부모가 있을 때만 보여 준다 (보강 요청과 같은 기준).
        boolean canRequestMakeup = !recognized && hasReceivableParent(tutoringId);

        // 타임라인은 저장 전에 만들었으므로 인정 휴강이면 1을 더한다. 정산했어도 방금 닫은 사이클 기준이다.
        int recognizedCount = timeline.recognizedCount() + (recognized ? 1 : 0);
        log.info("[휴강] tutoringId={}, sessionId={}, reason={}, recognized={}", tutoringId, session.getId(), reason, recognized);
        return CancelSessionResponse.builder()
                .sessionId(session.getId())
                .cancelReason(reason)
                .isRecognized(recognized)
                .recognizedCount(recognizedCount)
                .settlementSessionCount(timeline.settlementSessionCount())
                .canRequestMakeup(canRequestMakeup)
                .settlement(settlement)
                .build();
    }

    // 카톡을 받을 수 있는 학부모가 있는지. 초대 수락 전이어도 받을 수 있다 (3차 QA). 공유 정보 생성(POST /shares)과 같은 기준이다.
    private boolean hasReceivableParent(Long tutoringId) {
        return participantRepository.findShareableParents(List.of(tutoringId)).stream()
                .anyMatch(ShareRecipientFinder::canReceive);
    }

    private boolean isSameDayCancelRecognized(Long tutoringId, int cycleNo) {
        return TutoringPolicies.applicableTo(tutoringPolicyRepository.findAllByTutoringId(tutoringId), cycleNo)
                .map(TutoringPolicy::isSameDayCancelRecognized)
                .orElse(false);
    }
}
