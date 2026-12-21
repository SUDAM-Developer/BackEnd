package com.sudam.domain.report.service.draft;

import com.sudam.domain.cycle.entity.Cycle;
import com.sudam.domain.cycle.repository.CycleRepository;
import com.sudam.domain.record.repository.SessionRecordRepository;
import com.sudam.domain.report.entity.SettlementReport;
import com.sudam.domain.report.enums.ReportStatus;
import com.sudam.domain.report.exception.ReportException;
import com.sudam.domain.report.exception.code.ReportErrorCode;
import com.sudam.domain.report.repository.SettlementReportProgressRepository;
import com.sudam.domain.report.repository.SettlementReportRepository;
import com.sudam.domain.tutoring.entity.Tutoring;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/**
 * 리포트 코멘트 생성의 DB 단계(시작 · 완료 · 실패)
 */
@Service
@RequiredArgsConstructor
@Transactional
public class ReportCommentGenerationStore {

    private final SettlementReportRepository settlementReportRepository;
    private final SettlementReportProgressRepository settlementReportProgressRepository;
    private final SessionRecordRepository sessionRecordRepository;
    private final CycleRepository cycleRepository;
    private final Clock clock;

    /***
     * 함수 기능: 자동 생성을 시작한다. 아직 결과를 기다리는 리포트일 때만 재료를 돌려준다.
     * @param reportId 리포트 ID
     * @return 생성 재료. 시드 초안 · 선생님 코멘트가 있거나 발송했으면 빈 값
     */
    public Optional<ReportCommentInput> startAuto(Long reportId) {
        return settlementReportRepository.findWithTutoringById(reportId)
                .filter(SettlementReport::isAwaitingAutoDraft)
                .map(this::inputOf);
    }

    /***
     * 함수 기능: [초안 다시 만들기]를 시작한다. 기록이 여전히 부족하면 SKIPPED로 두고 빈 값을 돌려준다 (AI 호출 없음).
     * @param teacherId 로그인한 선생님 (= users.id)
     * @param reportId  리포트 ID
     * @return 생성 재료. 기록이 부족하면 빈 값
     * @throws ReportException 없거나 남의 리포트 REPORT404_1, 발송한 리포트 REPORT409_1
     */
    public Optional<ReportCommentInput> startRegenerate(Long teacherId, Long reportId) {
        // 1. 선생님 본인 과와의 정산리포트인지 확인
        SettlementReport report = settlementReportRepository.findWithTutoringById(reportId)
                .filter(found -> found.getTutoring().getTeacher().getId().equals(teacherId))
                .orElseThrow(() -> new ReportException(ReportErrorCode.REPORT_NOT_FOUND));
        // 2. 이미 SENT인 정산리포트일 경우 [초안 다시 만들기]가 불가능
        if (report.getStatus() == ReportStatus.SENT) {
            throw new ReportException(ReportErrorCode.REPORT_ALREADY_SENT);
        }
        // 3. 리포트 코멘트 생성 재료 조립. 관찰 메모가 0건이거나 세션 기록이 없으면 Ai 단계 스킵
        ReportCommentInput input = inputOf(report);
        if (input.hasTooFewRecords()) {
            report.skipDraft();
            return Optional.empty();
        }
        return Optional.of(input);
    }

    /***
     * 함수 기능: Ai 코멘트 생성 결과를 저장한다. 생성하는 동안 선생님이 코멘트를 먼저 저장했거나 발송했으면 넣지 않는다.
     * @return 초안을 넣었으면 true
     */
    public boolean completeAuto(Long reportId, ReportCommentDraft draft) {
        Optional<SettlementReport> awaiting = settlementReportRepository.findByIdForUpdate(reportId)
                .filter(SettlementReport::isAwaitingAutoDraft);
        awaiting.ifPresent(report -> report.applyAiDraft(
                draft.comment(), draft.softenedSentences(), LocalDateTime.now(clock)));
        return awaiting.isPresent();
    }

    /***
     * 함수 기능: 자동 생성 실패를 남긴다 (FAILED).
     */
    public void failAuto(Long reportId) {
        settlementReportRepository.findByIdForUpdate(reportId)
                .filter(SettlementReport::isAwaitingAutoDraft)
                .ifPresent(SettlementReport::failDraft);
    }

    /***
     * 함수 기능: [초안 다시 만들기] 결과를 넣는다.
     * @throws ReportException 그사이 발송했으면 REPORT409_1
     */
    public void completeRegenerate(Long reportId, ReportCommentDraft draft) {
        settlementReportRepository.findByIdForUpdate(reportId)
                .orElseThrow(() -> new ReportException(ReportErrorCode.REPORT_NOT_FOUND))
                .applyAiDraft(draft.comment(), draft.softenedSentences(), LocalDateTime.now(clock));
    }

    // 리포트 코멘트 생성 재료를 조립한다.
    private ReportCommentInput inputOf(SettlementReport report) {
        Cycle cycle = report.getCycle();
        Tutoring tutoring = report.getTutoring();
        List<ReportCommentInput.Lesson> lessons = sessionRecordRepository.findAllRecognizedInCycle(cycle.getId())
                .stream()
                .map(ReportCommentInput.Lesson::from)
                .sorted(Comparator.comparing(ReportCommentInput.Lesson::date))
                .toList();
        List<ReportCommentInput.Progress> progress = settlementReportProgressRepository
                .findAllByReportIdOrderBySortOrder(report.getId()).stream()
                .map(ReportCommentInput.Progress::from)
                .toList();
        // 직전 사이클 리포트의 코멘트 (말투 참고용). 첫 사이클이면 없다.
        String previousComment = cycleRepository.findByTutoringIdAndCycleNo(tutoring.getId(), cycle.getCycleNo() - 1)
                .flatMap(prev -> settlementReportRepository.findByCycleId(prev.getId()))
                .map(SettlementReport::getComment)
                .orElse(null);
        return ReportCommentInput.builder()
                .studentName(tutoring.getStudentName())
                .subjectName(tutoring.subjectNames())
                .completedCount(report.getCompletedCount())
                .targetCount(report.getTargetCount())
                .canceledCount(report.getCanceledCount())
                .homeworkRate(report.getHomeworkRate())
                .prevHomeworkRate(report.getPrevHomeworkRate())
                .understandingLevel(report.understandingLevel().orElse(null))
                .lessons(lessons)
                .progress(progress)
                .previousComment(previousComment)
                .build();
    }
}
