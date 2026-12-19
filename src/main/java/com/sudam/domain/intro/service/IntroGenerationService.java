package com.sudam.domain.intro.service;

import com.sudam.domain.intro.dto.response.IntroResponse;
import com.sudam.domain.intro.enums.IntroSectionKey;
import com.sudam.global.ai.AiClient;
import com.sudam.global.ai.AiRetry;
import com.sudam.global.ai.exception.AiException;
import com.sudam.global.ai.exception.code.AiErrorCode;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;

/**
 * 소개서 AI 진단 · 초안 생성 (11.2.2). [무료 진단 받기] · [다시 만들기] · [다시 시도]가 부른다.
 * 외부 AI 호출(최대 약 25초)이 DB 커넥션 · 잠금을 붙잡지 않도록 이 클래스에는 트랜잭션을 걸지 않는다.
 * 시작(PENDING) → AI 호출 → 끝(DONE) 또는 실패(FAILED)를 {@link IntroGenerationStore}의 짧은 트랜잭션으로 나눈다.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class IntroGenerationService {

    private final IntroGenerationStore store;
    private final AiClient aiClient;
    private final IntroDraftParser parser;
    private final IntroService introService;
    private final IntroReferenceCatalog referenceCatalog;
    private final AiRetry aiRetry;

    /***
     * 함수 기능: 저장된 입력으로 8칸을 새로 만든다. 고친 내용은 사라진다.
     * @param teacherId 로그인한 선생님 (= users.id)
     * @return 생성 후 소개서 화면 (GET과 같은 모양)
     * @throws com.sudam.domain.intro.exception.IntroException 프로필 없음(404_3) · 입력 없음(404_1) · 생성 중(409_1)
     * @throws AiException AI 실패 · 시간 초과 · 응답 해석 실패(503_1). 이때 FAILED로 남고 입력 · 이전 칸은 그대로다
     */
    public IntroResponse generate(Long teacherId) {
        IntroPromptInput input = store.start(teacherId);

        Map<IntroSectionKey, String> bodies;
        try {
            String system = IntroPrompt.system();
            List<IntroReference> references = referenceCatalog.select(input);
            // 생성 뒤 칸별 길이 · 금지어를 검사하고, 어긋나면 한 번 다시 만든다 (AiRetry). 모두 트랜잭션 밖이다.
            bodies = aiRetry.generate("소개서",
                    problems -> parser.parse(aiClient.generate(system, IntroPrompt.user(input, references, problems))),
                    IntroDraftCheck::problems, IntroDraftCheck::repair);
        } catch (AiException e) {
            store.fail(teacherId);
            throw e;
        } catch (RuntimeException e) {
            // 예상 못 한 오류도 PENDING으로 남기지 않는다. 화면은 같은 [다시 시도]를 보여 준다.
            log.error("[소개서 생성] 예상 못 한 오류 teacherId={}", teacherId, e);
            store.fail(teacherId);
            throw new AiException(AiErrorCode.AI_CALL_FAILED);
        }

        store.complete(teacherId, bodies);
        log.info("[소개서 생성]");
        return introService.get(teacherId);
    }
}
