package com.sudam.domain.makeup.service;

import com.sudam.domain.makeup.dto.request.AnswerMakeupRequest;
import com.sudam.domain.makeup.dto.response.ParentMakeupResponse;
import com.sudam.domain.makeup.entity.MakeupCandidate;
import com.sudam.domain.makeup.entity.MakeupRequest;
import com.sudam.domain.makeup.enums.MakeupRequestStatus;
import com.sudam.domain.makeup.exception.MakeupException;
import com.sudam.domain.makeup.exception.code.MakeupErrorCode;
import com.sudam.domain.makeup.repository.MakeupRequestRepository;
import com.sudam.domain.participant.entity.Participant;
import com.sudam.domain.participant.service.ParticipantLinkService;
import com.sudam.domain.push.service.PushNotificationService;
import com.sudam.domain.session.entity.Session;
import com.sudam.domain.session.repository.SessionRepository;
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
public class ParentMakeupService {

    private final ParticipantLinkService participantLinkService;
    private final MakeupRequestRepository makeupRequestRepository;
    private final SessionRepository sessionRepository;
    private final PushNotificationService pushNotificationService;
    private final Clock clock;

    /***
     * 함수 기능: 링크 토큰의 학부모가 자기 과외의 보강 요청(휴강 날짜 · 후보 · 상태)을 연다.
     *          링크를 처음 연 것이면 초대 수락으로 처리한다 (보강 링크로 먼저 들어온 경우).
     * @param linkToken       학부모 링크 토큰
     * @param makeupRequestId 보강 요청 ID
     * @return 휴강 날짜 · 상태 · 후보 (만료 여부 포함)
     */
    @Transactional
    public ParentMakeupResponse get(String linkToken, Long makeupRequestId) {
        Participant parent = participantLinkService.resolveParent(linkToken);
        participantLinkService.acceptInvite(parent);
        MakeupRequest makeupRequest = findOwn(parent, makeupRequestId);
        return ParentMakeupResponse.of(makeupRequest, LocalDateTime.now(clock));
    }

    /***
     * 함수 기능: 학부모가 후보 하나로 확정하거나 다른 날짜를 요청한다. 확정하면 보강 예정 회차를 만든다.
     * @param linkToken       학부모 링크 토큰
     * @param makeupRequestId 보강 요청 ID
     * @param answer          답변 종류 · 고른 후보 순번
     * @return 답변 후의 휴강 날짜 · 상태 · 후보 (조회와 같은 형식)
     */
    @Transactional
    public ParentMakeupResponse answer(String linkToken, Long makeupRequestId, AnswerMakeupRequest answer) {
        Participant parent = participantLinkService.resolveParent(linkToken);
        // 선생님 [다시 보내기] · 다른 학부모 답변과 겹쳐도 덮어쓰지 않도록 요청 행을 먼저 잠근다.
        makeupRequestRepository.findByIdForUpdate(makeupRequestId);
        MakeupRequest makeupRequest = findOwn(parent, makeupRequestId);
        LocalDateTime now = LocalDateTime.now(clock);

        switch (answer.choice()) {
            case CANDIDATE -> {
                MakeupCandidate candidate = pickCandidate(makeupRequest, answer.candidateIndex(), now);
                Session makeupSession = sessionRepository.save(Session.scheduleMakeup(
                        parent.getTutoring(), candidate.date(), candidate.startTime(), candidate.endTime()));
                // 이미 답한 요청이면 여기서 409가 나고, 트랜잭션이 롤백되어 위 보강 회차도 저장되지 않는다.
                makeupRequest.select(parent, makeupSession, now);
                pushNotificationService.makeupSelected(parent.getTutoring().getTeacher().getId(),
                        parent.getTutoring().getStudentName(), candidate.date(), candidate.startTime());
            }
            case OTHER_DATE -> {
                // 다시 요청하면 상태가 그대로라(멱등) 처음 요청할 때만 선생님께 알린다.
                boolean isFirstRequest = makeupRequest.getStatus() == MakeupRequestStatus.SENT;
                makeupRequest.requestOtherDate(now);
                if (isFirstRequest) {
                    pushNotificationService.makeupOtherDateRequested(parent.getTutoring().getTeacher().getId(),
                            parent.getTutoring().getId(), parent.getTutoring().getStudentName());
                }
            }
        }
        // 학부모는 MDC에 userId가 없어 참여자 ID를 남긴다. 링크 토큰은 남기지 않는다.
        log.info("[학부모 보강 답변] makeupRequestId={}, participantId={}, choice={}, status={}",
                makeupRequestId, parent.getId(), answer.choice(), makeupRequest.getStatus());
        return ParentMakeupResponse.of(makeupRequest, now);
    }

    // 링크의 과외 요청만 연다. 다른 과외의 요청도 '없음'으로 응답한다.
    private MakeupRequest findOwn(Participant parent, Long makeupRequestId) {
        return makeupRequestRepository.findWithTutoringById(makeupRequestId)
                .filter(found -> found.getCanceledSession().getTutoring().getId().equals(parent.getTutoring().getId()))
                .orElseThrow(() -> new MakeupException(MakeupErrorCode.MAKEUP_REQUEST_NOT_FOUND));
    }

    // 보낸 후보 수보다 큰 순번이거나 시작 시각이 지난 후보는 고를 수 없다.
    private static MakeupCandidate pickCandidate(MakeupRequest makeupRequest, int index, LocalDateTime now) {
        List<MakeupCandidate> candidates = makeupRequest.getCandidates();
        if (index >= candidates.size() || candidates.get(index).isExpiredAt(now)) {
            throw new MakeupException(MakeupErrorCode.UNAVAILABLE_CANDIDATE);
        }
        return candidates.get(index);
    }
}
