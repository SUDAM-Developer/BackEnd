package com.sudam.domain.curriculum.service;

import com.sudam.global.ai.exception.AiException;
import com.sudam.global.ai.exception.code.AiErrorCode;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.util.ArrayList;
import java.util.List;

/**
 * AI 응답 JSON에서 단계 · 교재를 꺼낸다.
 * 단계는 규칙의 단계 수와 같아야 하고 이름 · 내용이 비면 생성 실패(AI503_1)다.
 * 교재는 모자라면 기본표로 채운다 (단계보다 덜 중요하고, 교재 DB가 아직 없다). 길이는 컬럼에 맞게 자른다.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class CurriculumDraftParser {

    static final int NAME_MAX = 30;
    static final int CONTENT_MAX = 200;
    static final int PROGRESS_MAX = 50;
    static final int TEXTBOOK_MAX = 20;
    private static final int MAIN_TEXTBOOK_COUNT = 2;

    private final JsonMapper jsonMapper;

    /***
     * 함수 기능: 응답 문자열을 단계 · 교재로 바꾼다.
     * @param raw AiClient가 돌려준 JSON 문자열
     * @param plan 규칙 뼈대 (단계 수 · 교재 기본표)
     * @throws AiException JSON이 아니거나 단계 수가 다르거나 이름 · 내용이 빈 경우
     */
    public CurriculumDraft parse(String raw, CurriculumPlan plan) {
        JsonNode root;
        try {
            root = jsonMapper.readTree(raw);
        } catch (JacksonException e) {
            log.warn("[커리큘럼 생성] AI 응답이 JSON이 아님: {}", e.getOriginalMessage());
            throw new AiException(AiErrorCode.AI_CALL_FAILED);
        }

        JsonNode stageNodes = root.path("stages");
        int expected = plan.stages().size();
        if (!stageNodes.isArray() || stageNodes.size() != expected) {
            log.warn("[커리큘럼 생성] 단계 수가 다름: 기대 {}, 받음 {}", expected,
                    stageNodes.isArray() ? stageNodes.size() : "배열 아님");
            throw new AiException(AiErrorCode.AI_CALL_FAILED);
        }
        List<CurriculumDraft.Stage> stages = new ArrayList<>();
        for (int i = 0; i < expected; i++) {
            JsonNode node = stageNodes.get(i);
            String name = text(node.path("name"), NAME_MAX);
            String content = text(node.path("content"), CONTENT_MAX);
            if (name.isEmpty() || content.isEmpty()) {
                log.warn("[커리큘럼 생성] {}단계 이름 · 내용이 비어 있음", i + 1);
                throw new AiException(AiErrorCode.AI_CALL_FAILED);
            }
            String progress = text(node.path("progressText"), PROGRESS_MAX);
            stages.add(new CurriculumDraft.Stage(name, content, progress.isEmpty() ? null : progress));
        }

        List<String> mains = new ArrayList<>();
        JsonNode mainNodes = root.path("mainTextbooks");
        if (mainNodes.isArray()) {
            for (JsonNode node : mainNodes) {
                String name = text(node, TEXTBOOK_MAX);
                if (!name.isEmpty() && !mains.contains(name) && mains.size() < MAIN_TEXTBOOK_COUNT) {
                    mains.add(name);
                }
            }
        }
        for (String fallback : plan.defaultTextbooks().mainCandidates()) {
            if (mains.size() < MAIN_TEXTBOOK_COUNT && !mains.contains(fallback)) {
                mains.add(fallback);
            }
        }
        String sub = text(root.path("subTextbook"), TEXTBOOK_MAX);
        return new CurriculumDraft(stages, mains, sub.isEmpty() ? plan.defaultTextbooks().sub() : sub);
    }

    private static String text(JsonNode node, int max) {
        if (!node.isString()) {
            return "";
        }
        String value = CurriculumRule.cut(node.asString(), max);
        return value == null ? "" : value;
    }
}
