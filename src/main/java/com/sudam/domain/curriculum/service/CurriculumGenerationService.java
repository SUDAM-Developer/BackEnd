package com.sudam.domain.curriculum.service;

import com.sudam.domain.curriculum.dto.response.CurriculumResponse;
import com.sudam.domain.curriculum.exception.CurriculumException;
import com.sudam.domain.user.enums.Subject;
import com.sudam.global.ai.AiClient;
import com.sudam.global.ai.AiRetry;
import com.sudam.global.ai.exception.AiException;
import com.sudam.global.ai.exception.code.AiErrorCode;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * 커리큘럼 AI 초안 (11.3.1 [커리큘럼 초안 받기] · 11.4.1 [다시 만들기] · 11.5.2 승인 후 [커리큘럼 받기]).
 * 외부 AI 호출(최대 약 25초)이 DB 커넥션 · 잠금을 붙잡지 않도록 이 클래스에는 트랜잭션을 걸지 않는다.
 * 시작(PENDING) → AI 호출 → 끝(DONE, 처음이면 이용권 사용) 또는 실패(FAILED, 차감 없음)를
 * {@link CurriculumGenerationStore}의 짧은 트랜잭션으로 나눈다.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class CurriculumGenerationService {

    private final CurriculumGenerationStore store;
    private final AiClient aiClient;
    private final CurriculumDraftParser parser;
    private final CurriculumService curriculumService;
    private final CurriculumReferenceCatalog referenceCatalog;
    private final AiRetry aiRetry;

    /***
     * 함수 기능: 상담 학생 값으로 커리큘럼을 새로 만든다. 같은 학생이면 덮어쓰고(고친 내용은 사라짐) 이용권을 더 쓰지 않는다.
     * @param teacherId 로그인한 선생님 (= users.id)
     * @param consultStudentId 상담 학생
     * @return 만든 커리큘럼 화면
     * @throws com.sudam.domain.consult.exception.ConsultException 상담 학생 없음 (CONSULT404_1)
     * @throws CurriculumException 이용권 없음(402_1) · 입금 확인 중(402_2) · 생성 중(409_1) · 과외로 만든 뒤(409_2)
     * @throws AiException AI 실패 · 시간 초과 · 응답 해석 실패(503_1). FAILED로 남고 이용권은 차감되지 않는다
     */
    public CurriculumResponse generate(Long teacherId, Long consultStudentId) {
        CurriculumGenerationStore.Started started = store.start(teacherId, consultStudentId);
        Long curriculumId = started.curriculumId();

        CurriculumDraft draft;
        try {
            CurriculumInput input = started.input();
            CurriculumPlan plan = started.plan();
            Subject subject = input.subject();
            String system = CurriculumPrompt.system(plan.stages().size());
            List<CurriculumReference> references = referenceCatalog.select(input);
            List<String> textbookCandidates = referenceCatalog.textbookCandidates(subject);
            // 생성 뒤 금지어 · 교재 허용 목록을 검사하고, 어긋나면 한 번 다시 만든다 (AiRetry). 모두 트랜잭션 밖이다.
            draft = aiRetry.generate("커리큘럼",
                    problems -> parser.parse(aiClient.generate(system,
                            CurriculumPrompt.user(input, plan, references, textbookCandidates, problems)), plan),
                    candidate -> CurriculumDraftCheck.problems(candidate, subject, plan, referenceCatalog),
                    candidate -> CurriculumDraftCheck.repair(candidate, subject, plan, referenceCatalog));
        } catch (AiException e) {
            store.fail(curriculumId);
            throw e;
        } catch (RuntimeException e) {
            // 예상 못 한 오류도 PENDING으로 남기지 않는다. 화면은 같은 [다시 시도]를 보여 준다.
            log.error("[커리큘럼 생성] 예상 못 한 오류 curriculumId={}", curriculumId, e);
            store.fail(curriculumId);
            throw new AiException(AiErrorCode.AI_CALL_FAILED);
        }

        try {
            store.complete(teacherId, curriculumId, started.plan(), draft, started.input().studentName());
        } catch (CurriculumException e) {
            // 그사이 이용권이 없어졌으면(다른 학생 생성이 먼저 씀) 끝내기는 롤백되고 실패로 남긴다.
            store.fail(curriculumId);
            throw e;
        }
        log.info("[커리큘럼 생성] consultStudentId={}, curriculumId={}", consultStudentId, curriculumId);
        return curriculumService.get(teacherId, curriculumId);
    }
}
