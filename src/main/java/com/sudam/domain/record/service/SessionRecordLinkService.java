package com.sudam.domain.record.service;

import com.sudam.domain.cycle.entity.Cycle;
import com.sudam.domain.participant.entity.Participant;
import com.sudam.domain.participant.service.ParticipantLinkService;
import com.sudam.domain.record.dto.response.ParentLessonUpdateResponse;
import com.sudam.domain.record.dto.response.SessionHomeworkResponse;
import com.sudam.domain.record.entity.SessionRecord;
import com.sudam.domain.record.exception.RecordException;
import com.sudam.domain.record.exception.code.RecordErrorCode;
import com.sudam.domain.record.repository.SessionProgressRepository;
import com.sudam.domain.record.repository.SessionRecordRepository;
import com.sudam.domain.session.entity.Session;
import com.sudam.domain.session.repository.SessionRepository;
import com.sudam.domain.share.enums.ShareKind;
import com.sudam.domain.share.service.LinkShareRecorder;
import com.sudam.domain.tutoring.entity.Tutoring;
import com.sudam.domain.tutoring.entity.TutoringPolicies;
import com.sudam.domain.tutoring.entity.TutoringPolicy;
import com.sudam.domain.tutoring.repository.TutoringPolicyRepository;
import com.sudam.global.exception.ProjectException;
import com.sudam.global.exception.code.GeneralErrorCode;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * 학부모 · 학생이 카톡 [근황 보기] · [숙제 보기]로 기록한 회차 하나를 연다 (#216).
 * 열면 그 회차 카톡 공유에 열람을 남긴다 (발송 기록 '확인함').
 * 로그인 대신 참여자 링크 토큰으로 본인을 확인하고, 그 과외의 기록한 회차만 열린다.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class SessionRecordLinkService {

    // 수업 근황의 '지난 근황' 개수.
    private static final int RECENT_UPDATE_COUNT = 3;

    private final ParticipantLinkService participantLinkService;
    private final SessionRecordRepository sessionRecordRepository;
    private final SessionProgressRepository sessionProgressRepository;
    private final SessionRepository sessionRepository;
    private final TutoringPolicyRepository tutoringPolicyRepository;
    private final LinkShareRecorder linkShareRecorder;
    private final Clock clock;

    /***
     * 함수 기능: 학부모 링크로 기록한 회차의 수업 근황과 그 전 근황 최근 3회를 돌려준다.
     *          링크를 처음 연 것이면 초대 수락으로 처리한다 (근황 링크로 먼저 들어온 경우).
     * @param linkToken 학부모 링크 토큰
     * @param sessionId 기록한 회차 ID (카톡 공유의 sourceId)
     * @return 수업 현황 · 이해도 · 지난 숙제 · 오늘 진도 · 다음 숙제 · 지난 근황 (관찰 메모는 비공개라 넣지 않는다)
     * @throws com.sudam.domain.participant.exception.ParticipantException 링크가 없거나 만료 · 폐기됐거나 학부모가 아니면 PARTICIPANT404_1
     * @throws RecordException 회차가 없거나, 링크의 과외 회차가 아니거나, 기록 전이면 RECORD404_5
     */
    @Transactional
    public ParentLessonUpdateResponse getLessonUpdate(String linkToken, Long sessionId) {
        // 학부모 링크와 과외의 기록한 회차인지 확인, 열람 기록 및 첫 입장 초대 수락
        Participant parent = participantLinkService.resolveParent(linkToken);
        SessionRecord record = findRecord(parent.getTutoring(), sessionId);
        markViewedAndAcceptInvite(ShareKind.LESSON_UPDATE, sessionId, parent);

        // 지난 근황 3개 조회
        Session session = record.getSession();
        Tutoring tutoring = session.getTutoring();
        List<SessionRecord> recent = sessionRecordRepository.findRecentBefore(tutoring.getId(),
                session.getSessionDate(), Limit.of(RECENT_UPDATE_COUNT));

        // 해당 회차와 지난 3회의 진도를 회차별로 묶음
        List<Long> sessionIds = Stream.concat(Stream.of(session), recent.stream().map(SessionRecord::getSession))
                .map(Session::getId)
                .toList();
        Map<Long, List<ParentLessonUpdateResponse.Progress>> progressBySession = sessionProgressRepository
                .findAllWithTextbookBySessionIdIn(sessionIds).stream()
                .collect(Collectors.groupingBy(progress -> progress.getSession().getId(),
                        Collectors.mapping(ParentLessonUpdateResponse.Progress::from, Collectors.toList())));

        return ParentLessonUpdateResponse.builder()
                .studentName(tutoring.getStudentName())
                .teacherName(tutoring.getTeacher().getName())
                .date(session.getSessionDate())
                .cycle(cycleOf(session))
                .understanding(record.getUnderstanding())
                .previousHomeworkResult(record.getPreviousHomeworkResult())
                .progress(progressBySession.getOrDefault(session.getId(), List.of()))
                .nextHomework(record.getNextHomework())
                .observationMemo(null) // 관찰 메모는 비공개다. 프론트가 칸을 지울 때까지 필드만 남긴다 (#232)
                .recentUpdates(recent.stream()
                        .map(SessionRecord::getSession)
                        .map(past -> new ParentLessonUpdateResponse.RecentUpdate(past.getSessionDate(),
                                progressBySession.getOrDefault(past.getId(), List.of())))
                        .toList())
                .build();
    }

    /***
     * 함수 기능: 학부모 링크로 기록한 회차의 다음 숙제와 그 회차 교재를 돌려준다. 이해도는 넣지 않는다.
     *          링크를 처음 연 것이면 초대 수락으로 처리한다.
     * @param linkToken 학부모 링크 토큰
     * @param sessionId 기록한 회차 ID (카톡 공유의 sourceId)
     * @return 선생님 이름 · 수업 날짜 · 교재 · 다음 숙제
     * @throws com.sudam.domain.participant.exception.ParticipantException 링크가 없거나 만료 · 폐기됐거나 학부모가 아니면 PARTICIPANT404_1
     * @throws RecordException 그 과외의 기록한 회차가 아니면 RECORD404_5
     */
    @Transactional
    public SessionHomeworkResponse getHomework(String linkToken, Long sessionId) {
        Participant parent = participantLinkService.resolveParent(linkToken);
        SessionRecord record = findRecord(parent.getTutoring(), sessionId);
        markViewedAndAcceptInvite(ShareKind.HOMEWORK, sessionId, parent);
        return homeworkOf(record);
    }

    /***
     * 함수 기능: 학생 링크로 기록한 회차의 다음 숙제와 그 회차 교재를 돌려준다. 학부모 화면과 같은 내용이다.
     *          링크를 처음 연 것이면 초대 수락으로 처리한다 (학생 링크 열기와 같음).
     * @param linkToken 학생 링크 토큰
     * @param sessionId 기록한 회차 ID (카톡 공유의 sourceId)
     * @return 선생님 이름 · 수업 날짜 · 교재 · 다음 숙제
     * @throws com.sudam.domain.participant.exception.ParticipantException 링크가 없거나 만료 · 폐기됐거나 학생이 아니면 PARTICIPANT404_1
     * @throws RecordException 그 과외의 기록한 회차가 아니면 RECORD404_5
     */
    @Transactional
    public SessionHomeworkResponse getHomeworkForStudent(String linkToken, Long sessionId) {
        Participant student = participantLinkService.resolveStudent(linkToken);
        SessionRecord record = findRecord(student.getTutoring(), sessionId);
        markViewedAndAcceptInvite(ShareKind.HOMEWORK, sessionId, student);
        return homeworkOf(record);
    }

    // 이 사람에게 보낸 그 회차 카톡을 발송 기록 '확인함'으로 만들고, 링크를 처음 연 것이면 초대를 수락한다.
    // 공유 만들기(ShareService)가 link_shares → participants 순서로 잠그므로 같은 순서를 지킨다. 바꾸면 동시에 보낼 때 교착이 난다.
    private void markViewedAndAcceptInvite(ShareKind kind, Long sessionId, Participant viewer) {
        linkShareRecorder.markSessionViewed(kind, sessionId, viewer.getId(), LocalDateTime.now(clock));
        participantLinkService.acceptInvite(viewer);
    }

    // 링크의 과외에서 기록한 회차의 기록.
    private SessionRecord findRecord(Tutoring tutoring, Long sessionId) {
        return sessionRecordRepository.findWithTutoringBySessionId(sessionId)
                .filter(record -> record.getSession().getTutoring().getId().equals(tutoring.getId()))
                .orElseThrow(() -> new RecordException(RecordErrorCode.RECORD_NOT_FOUND));
    }

    // 기록한 회차의 교재 이름과 다음 숙제로 [다음 숙제] 화면을 만든다.
    private SessionHomeworkResponse homeworkOf(SessionRecord record) {
        Session session = record.getSession();
        List<String> textbooks = sessionProgressRepository.findAllWithTextbookBySessionIdIn(List.of(session.getId()))
                .stream()
                .map(progress -> progress.getTextbook().getName())
                .toList();
        return SessionHomeworkResponse.builder()
                .teacherName(session.getTutoring().getTeacher().getName())
                .date(session.getSessionDate())
                .textbooks(textbooks)
                .nextHomework(record.getNextHomework())
                .build();
    }

    // 수업 현황 'n/N': 그 사이클 인정 회차 중 몇 번째인지와, 그 사이클에 적용되는 정책의 정산 회차.
    private ParentLessonUpdateResponse.Cycle cycleOf(Session session) {
        Cycle cycle = session.getCycle();
        int noInCycle = sessionRepository.findRecognizedInCycle(cycle.getId()).indexOf(session) + 1;
        int settlementSessionCount = TutoringPolicies
                .applicableTo(tutoringPolicyRepository.findAllByTutoringId(session.getTutoring().getId()),
                        cycle.getCycleNo())
                .map(TutoringPolicy::getSettlementSessionCnt)
                .orElseThrow(() -> new ProjectException(GeneralErrorCode.INTERNAL_SERVER_ERROR));
        return ParentLessonUpdateResponse.Cycle.builder()
                .noInCycle(noInCycle)
                .settlementSessionCount(settlementSessionCount)
                .build();
    }
}
