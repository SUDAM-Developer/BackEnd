package com.sudam.domain.record.service;

import com.sudam.domain.cycle.entity.Cycle;
import com.sudam.domain.cycle.enums.CycleStatus;
import com.sudam.domain.cycle.repository.CycleRepository;
import com.sudam.domain.record.dto.request.SaveRecordRequest;
import com.sudam.domain.record.dto.request.SaveRecordRequest.ProgressRequest;
import com.sudam.domain.record.dto.request.UpdateRecordRequest;
import com.sudam.domain.record.dto.response.SaveRecordResponse;
import com.sudam.domain.record.dto.response.UpdateRecordResponse;
import com.sudam.domain.record.entity.SessionProgress;
import com.sudam.domain.record.entity.SessionRecord;
import com.sudam.domain.record.exception.RecordException;
import com.sudam.domain.record.exception.code.RecordErrorCode;
import com.sudam.domain.record.repository.SessionProgressRepository;
import com.sudam.domain.record.repository.SessionRecordRepository;
import com.sudam.domain.report.entity.SettlementReport;
import com.sudam.domain.report.enums.ReportStatus;
import com.sudam.domain.report.repository.SettlementReportRepository;
import com.sudam.domain.report.service.SettlementReportGenerator;
import com.sudam.domain.session.entity.Session;
import com.sudam.domain.session.enums.SessionStatus;
import com.sudam.domain.session.repository.SessionRepository;
import com.sudam.domain.session.service.LessonSlot;
import com.sudam.domain.settlement.dto.SettlementResult;
import com.sudam.domain.settlement.service.SettlementService;
import com.sudam.domain.tutoring.entity.Textbook;
import com.sudam.domain.tutoring.entity.Tutoring;
import com.sudam.domain.tutoring.entity.TutoringPolicies;
import com.sudam.domain.tutoring.entity.TutoringPolicy;
import com.sudam.domain.tutoring.enums.TutoringStatus;
import com.sudam.domain.tutoring.exception.TutoringException;
import com.sudam.domain.tutoring.exception.code.TutoringErrorCode;
import com.sudam.domain.tutoring.repository.TextbookRepository;
import com.sudam.domain.tutoring.repository.TutoringPolicyRepository;
import com.sudam.domain.tutoring.repository.TutoringRepository;
import com.sudam.domain.tutoring.repository.TutoringScheduleRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 수업 기록 서비스. 수업 한 회차를 기록하면 회차 · 기록 · 진도 행을 저장하고
 * (저장 전 정규 회차는 회차 행을 새로 만들고, 저장된 예정 회차는 그 행을 완료로 바꾼다),
 * 정산 회차를 채웠으면 같은 트랜잭션에서 정산까지 실행한 뒤 사이클 진행 현황과 정산 결과를 돌려준다.
 */
@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class TutoringRecordService {

    private final TutoringRepository tutoringRepository;
    private final TutoringScheduleRepository tutoringScheduleRepository;
    private final RecordLessonFinder recordLessonFinder;
    private final TextbookRepository textbookRepository;
    private final TutoringPolicyRepository tutoringPolicyRepository;
    private final CycleRepository cycleRepository;
    private final SessionRepository sessionRepository;
    private final SessionRecordRepository sessionRecordRepository;
    private final SessionProgressRepository sessionProgressRepository;
    private final SettlementService settlementService;
    private final SettlementReportRepository settlementReportRepository;
    private final SettlementReportGenerator settlementReportGenerator;
    private final Clock clock;

    /***
     * 함수 기능: 수업 한 회차를 기록한다. 회차 · 기록 · 진도를 저장하고,
     *          인정 회차가 정산 회차에 닿으면 같은 트랜잭션에서 정산(사이클 교체 · 리포트 · 청구)한다.
     * @param teacherId 로그인한 선생님 (= users.id)
     * @param tutoringId 과외 ID
     * @param request 기록 요청. sessionId 또는 (scheduleId, originalDate)로 회차를 가리키거나, recordDate만 보내 추가 회차로 기록한다
     * @return 회차 ID, 사이클 안 번호, 사이클 진행 현황, 정산 결과
     */
    @Transactional
    public SaveRecordResponse save(Long teacherId, Long tutoringId, SaveRecordRequest request) {
        // 1. 과외 조회: 과외를 잠그고 가져온다. 없거나 삭제됐거나 다른 선생님의 과외면 RECORD404_1.
        //    저장이 연달아 와도 한 줄로 서서 같은 날 추가 회차가 두 번 생기지 않는다 (정산과 같은 잠금).
        Tutoring tutoring = tutoringRepository.findByIdForUpdate(tutoringId)
                .filter(found -> !found.isDeleted() && found.getTeacher().getId().equals(teacherId))
                .orElseThrow(() -> new RecordException(RecordErrorCode.TUTORING_NOT_FOUND));

        // 2. 회차 찾기: 기록할 수 있는 예정 회차만 돌아온다. 추가 회차는 찾을 회차가 없으니 정산 날짜만 검사한다.
        LessonSlot lesson = null;
        LocalDate date;
        if (request.isExtra()) {
            date = request.recordDate();
            recordLessonFinder.checkNotBeforeStart(tutoring, date);
            recordLessonFinder.checkNotSettled(tutoring, date);
            // 같은 날 기록이 있으면 덮어쓰기(기록 수정)로 가야 한다. 인정 회차가 하나 더 생기면 정산이 일찍 돈다.
            if (sessionRepository.existsByTutoringIdAndSessionDateAndStatus(tutoringId, date, SessionStatus.COMPLETED)) {
                throw new RecordException(RecordErrorCode.SAME_DAY_RECORDED);
            }
        } else {
            lesson = recordLessonFinder.find(tutoring, request.toLessonRef());
            // [그 수업으로]: 기록 날짜가 예정일과 다르면 정규 회차 · ±3일 안인지 확인한다.
            date = request.recordDate() == null ? lesson.date() : request.recordDate();
            if (!date.equals(lesson.date())) {
                recordLessonFinder.checkMovable(tutoring, lesson, date);
            }
        }

        // 3. 날짜 검사: 오늘보다 뒤면 아직 하지 않은 수업이다. 오늘은 통과한다. 보강 회차도 실제 수업 날짜로 본다.
        if (date.isAfter(LocalDate.now(clock))) {
            throw new RecordException(RecordErrorCode.FUTURE_SESSION_DATE);
        }

        // 4. 진도 검사: 진도 범위와 교재 소속을 확인하고, 교재를 ID로 찾을 수 있는 Map으로 받는다.
        Map<Long, Textbook> textbooks = findTextbooks(tutoringId, request.progress());

        // 5. 사이클 조회: 과외의 진행 중 사이클을 가져온다. 없으면 RECORD409_2.
        Cycle cycle = cycleRepository.findByTutoringIdAndStatus(tutoringId, CycleStatus.IN_PROGRESS)
                .orElseThrow(() -> new RecordException(RecordErrorCode.NO_IN_PROGRESS_CYCLE));

        // 6. 회차 저장: 추가 회차는 EXTRA 행을 새로 만들고, 저장된 예정 회차(보강 · 시간 변경)는 새 행 없이
        //    그 행을 완료 · 인정 회차로 바꾸고, 저장 전 정규 회차는 완료 · 인정 회차로 sessions 행을 만든다.
        Session session;
        if (lesson == null) {
            session = sessionRepository.save(Session.completeExtra(tutoring, cycle, date));
        } else if (lesson.isStored()) {
            session = sessionRepository.findById(lesson.sessionId())
                    .orElseThrow(() -> new RecordException(RecordErrorCode.SESSION_NOT_FOUND));
            session.complete(cycle, date);
        } else {
            session = sessionRepository.save(Session.completeRegular(tutoring, cycle,
                    tutoringScheduleRepository.getReferenceById(lesson.scheduleId()), lesson.originalDate(), date));
        }

        // 7. 기록 저장: 이해도 · 숙제 · 관찰 메모를 session_records 행 1개로 저장한다.
        sessionRecordRepository.save(SessionRecord.create(session, request.understanding(),
                request.previousHomeworkResult(), request.nextHomework(), request.observationMemo()));

        // 8. 진도 저장: 요청한 교재마다 session_progress 행을 만들어 한 번에 저장한다.
        sessionProgressRepository.saveAll(request.progress().stream()
                .map(progress -> SessionProgress.create(session, textbooks.get(progress.textbookId()),
                        progress.startPosition(), progress.endPosition()))
                .toList());

        // 9. 응답 계산: 진행 중 사이클의 인정 회차를 정렬해 가져온다.
        List<Session> recognized = sessionRepository.findRecognizedInCycle(cycle.getId());
        int noInCycle = recognized.indexOf(session) + 1;
        int settlementSessionCount = settlementSessionCount(tutoringId, cycle.getCycleNo());

        // 10. 정산: 인정 회차가 정산 회차에 닿았으면 정산한다. 닿지 않았으면 settled = false가 돌아온다.
        //     같은 트랜잭션이라 정산 쪽 조회에도 방금 저장한 회차가 보인다.
        SettlementResult settlement = settlementService.settleIfReached(tutoringId);

        // 정산 문의('왜 정산이 안 됐어요?')에 답할 수 있게 회차 · 정산 결과를 남긴다. 기록 내용(메모 · 숙제)은 남기지 않는다.
        log.info("[수업 기록] tutoringId={}, sessionId={}, cycleNo={}, noInCycle={}, settled={}, reportId={}, invoiceId={}",
                tutoringId, session.getId(), cycle.getCycleNo(), noInCycle, settlement.settled(),
                settlement.reportId(), settlement.invoiceId());
        return SaveRecordResponse.of(session.getId(), noInCycle, cycle.getCycleNo(), recognized.size(),
                settlementSessionCount, settlement);
    }

    /***
     * 함수 기능: 이미 저장한 회차 기록을 고친다
     * @param teacherId 로그인한 선생님 (= users.id)
     * @param sessionId 기록한 회차 ID
     * @param request 기록 수정 요청
     * @return 회차 ID, 리포트 재계산 여부
     */
    @Transactional
    public UpdateRecordResponse update(Long teacherId, Long sessionId, UpdateRecordRequest request) {
        // 1. 회차 조회: 없거나 삭제됐거나 다른 선생님 과외의 회차면 RECORD404_4.
        Session session = sessionRepository.findById(sessionId)
                .filter(found -> !found.getTutoring().isDeleted()
                        && found.getTutoring().getTeacher().getId().equals(teacherId))
                .orElseThrow(() -> new RecordException(RecordErrorCode.SESSION_NOT_FOUND));

        // 종료한 과외의 기록은 보기만 한다 (3차 QA). 정산이 끝난 기록이 바뀌지 않게 TUTORING409_2로 막는다.
        if (session.getTutoring().getStatus() == TutoringStatus.ENDED) {
            throw new TutoringException(TutoringErrorCode.TUTORING_ENDED);
        }

        // 2. 기록 조회: 보강 예정 · 휴강 회차처럼 기록이 없으면 RECORD409_6.
        SessionRecord record = sessionRecordRepository.findBySessionId(sessionId)
                .orElseThrow(() -> new RecordException(RecordErrorCode.NOT_RECORDED));

        // 3. 진도 검사: 저장과 같은 기준으로 진도 범위와 교재 소속을 확인한다.
        Map<Long, Textbook> textbooks = findTextbooks(session.getTutoring().getId(), request.progress());

        // 4. 리포트 조회: 진행 중 사이클이거나 리포트 없이 종료한 사이클이면 없다.
        //    발송 확인 · AI 초안 · 코멘트 저장이 잠그고 바꾼 값을 옛 값으로 덮어쓰지 않도록 잠근 뒤 상태를 본다.
        Optional<SettlementReport> report = settlementReportRepository.findByCycleIdForUpdate(session.getCycle().getId());

        // 5. 기록 수정: 기록 값을 바꾸고, 진도는 지운 뒤 요청대로 다시 저장한다.
        //    진도만 고쳐도 recordChanged 비교에 잡히도록 기록 행의 수정 시각은 항상 갱신한다.
        record.update(request.understanding(), request.previousHomeworkResult(),
                request.nextHomework(), request.observationMemo());
        sessionRecordRepository.touchUpdatedAt(record.getId(), LocalDateTime.now(clock));
        sessionProgressRepository.deleteAllBySessionId(sessionId);
        sessionProgressRepository.saveAll(request.progress().stream()
                .map(progress -> SessionProgress.create(session, textbooks.get(progress.textbookId()),
                        progress.startPosition(), progress.endPosition()))
                .toList());

        // 6. 재계산: 발송 전 리포트면 바뀐 기록으로 통계 · 진도 표를 다시 계산하고,
        //    코멘트가 예전 통계와 어긋난 채 나가지 않도록 확인을 해제한다 (다시 확인해야 발송).
        Optional<SettlementReport> unsent = report.filter(found -> found.getStatus() == ReportStatus.GENERATED);
        unsent.ifPresent(found -> {
            settlementReportGenerator.recalculate(found);
            found.resetReview();
        });

        log.info("[수업 기록 수정] sessionId={}, reportRecalculated={}", sessionId, unsent.isPresent());
        return new UpdateRecordResponse(sessionId, unsent.isPresent());
    }

    /***
     * 함수 기능: 진도 범위와 교재 소속을 확인하고, 진도 행을 만들 때 쓰도록 교재를 ID로 묶어 돌려준다.
     * @param tutoringId 과외 ID
     * @param progress 요청한 교재별 진도
     * @return 교재 ID → 교재
     */
    private Map<Long, Textbook> findTextbooks(Long tutoringId, List<ProgressRequest> progress) {
        // 교재마다 시작 진도가 끝 진도 이하인지 확인한다.
        for (ProgressRequest item : progress) {
            if (item.startPosition() > item.endPosition()) {
                throw new RecordException(RecordErrorCode.INVALID_PROGRESS_RANGE);
            }
        }
        // 요청한 교재를 한 번에 조회하고, 이 과외의 교재만 남겨 ID → 교재 Map으로 만든다.
        List<Long> textbookIds = progress.stream().map(ProgressRequest::textbookId).toList();
        Map<Long, Textbook> textbooks = textbookRepository.findAllById(textbookIds).stream()
                .filter(textbook -> textbook.getTutoring().getId().equals(tutoringId))
                .collect(Collectors.toMap(Textbook::getId, Function.identity()));
        // 남은 교재 수가 요청 수보다 적으면 없는 교재나 다른 과외의 교재가 섞여 있다.
        if (textbooks.size() != textbookIds.size()) {
            throw new RecordException(RecordErrorCode.TEXTBOOK_NOT_FOUND);
        }
        return textbooks;
    }

    /***
     * 함수 기능: 사이클에 적용되는 과외 정책을 골라 정산 회차를 돌려준다.
     * @param tutoringId 과외 ID
     * @param cycleNo 사이클 번호
     * @return 정산 회차 (정산까지 채워야 하는 인정 회차 수)
     * @throws IllegalStateException 적용할 정책이 없는 경우. 과외를 만들 때 정책을 함께 저장하므로 데이터 이상이다
     */
    private int settlementSessionCount(Long tutoringId, int cycleNo) {
        return TutoringPolicies.applicableTo(tutoringPolicyRepository.findAllByTutoringId(tutoringId), cycleNo)
                .map(TutoringPolicy::getSettlementSessionCnt)
                .orElseThrow(() -> new IllegalStateException("적용할 과외 정책이 없습니다. tutoringId=" + tutoringId));
    }
}
