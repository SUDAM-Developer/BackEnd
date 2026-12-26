package com.sudam.domain.report.service.draft;

import com.sudam.domain.report.dto.response.ReportCommentResponse;
import com.sudam.domain.report.exception.ReportException;
import com.sudam.domain.report.service.ReportCommentService;
import com.sudam.global.ai.AiClient;
import com.sudam.global.ai.exception.AiException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Optional;

/**
 * 정산 리포트 코멘트 AI 초안 생성. 자동 생성(정산 직후, 비동기)과 [초안 다시 만들기](동기)가 부른다.
 * 외부 AI 호출(최대 약 25초)이 DB 커넥션 · 잠금을 붙잡지 않도록 이 클래스에는 트랜잭션을 걸지 않는다.
 * DB 단계는 {@link ReportCommentGenerationStore}의 짧은 트랜잭션으로 나눈다.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ReportCommentGenerationService {

    private final ReportCommentGenerationStore store;
    private final AiClient aiClient;
    private final ReportCommentDraftParser parser;
    private final ReportCommentService reportCommentService;

    /***
     * 함수 기능: 정산 직후 초안을 만든다. 비동기라 받을 곳이 없으므로 실패해도 예외를 던지지 않고 FAILED로 남긴다.
     * @param reportId 방금 만든 리포트 ID
     */
    public void generateAfterSettlement(Long reportId) {
        Optional<ReportCommentInput> input = store.startAuto(reportId);
        if (input.isEmpty()) {
            log.info("[리포트 코멘트 생성] 자동 생성 건너뜀 (이미 코멘트가 있거나 발송함) reportId={}", reportId);
            return;
        }
        try {
            boolean applied = store.completeAuto(reportId, draftOf(input.get()));
            log.info("[리포트 코멘트 생성] 자동 생성 완료 reportId={}, applied={}", reportId, applied);
        } catch (RuntimeException e) {
            log.warn("[리포트 코멘트 생성] 자동 생성 실패 reportId={}", reportId, e);
            store.failAuto(reportId);
        }
    }

    /***
     * 함수 기능: [초안 다시 만들기]. 새 초안으로 덮어쓰고 확인을 해제한다. 기록이 여전히 부족하면 SKIPPED로 둔다.
     * @param teacherId 로그인한 선생님 (= users.id)
     * @param reportId  리포트 ID
     * @return 다시 만든 뒤 코멘트 응답 (조회와 같은 모양)
     * @throws ReportException 없거나 남의 리포트 REPORT404_1, 발송한 리포트 REPORT409_1
     * @throws AiException AI 실패 · 시간 초과 · 응답 해석 실패(AI503_1). 이때 리포트는 바뀌지 않는다
     */
    public ReportCommentResponse regenerate(Long teacherId, Long reportId) {
        Optional<ReportCommentInput> input = store.startRegenerate(teacherId, reportId);
        input.ifPresent(reportCommentInput -> store.completeRegenerate(reportId, draftOf(reportCommentInput)));
        log.info("[리포트 코멘트 다시 만들기] reportId={}, regenerated={}", reportId, input.isPresent());
        return reportCommentService.get(teacherId, reportId);
    }

    // 관찰 메모가 없으면 부드럽게 바꿀 원문도 없다. AI가 '없음'을 원문으로 지어내도 버린다.
    private ReportCommentDraft draftOf(ReportCommentInput input) {
        ReportCommentDraft draft = parser.parse(aiClient.generate(ReportCommentPrompt.system(),
                ReportCommentPrompt.user(input)));
        return input.hasMemo() ? draft : new ReportCommentDraft(draft.comment(), List.of());
    }
}
