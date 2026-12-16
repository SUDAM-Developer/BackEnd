package com.sudam.domain.report.service.draft;

import com.sudam.domain.report.entity.SoftenedSentence;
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

// AI 응답 JSON에서 코멘트와 부드럽게 바꾼 문장을 꺼낸다.
@Slf4j
@Component
@RequiredArgsConstructor
public class ReportCommentDraftParser {

    // 코멘트 저장(PUT)의 길이 제한
    private static final int MAX_COMMENT_LENGTH = 1000;

    private final JsonMapper jsonMapper;

    /***
     * 함수 기능: 응답 문자열을 코멘트 초안으로 바꾼다. 짝이 안 맞는 부드럽게 바꾼 문장은 버린다.
     * @param raw AiClient가 돌려준 JSON 문자열
     * @return 코멘트 초안 (앞뒤 공백 제거)
     * @throws AiException JSON이 아니거나, 코멘트가 비었거나 1,000자를 넘는 경우
     */
    public ReportCommentDraft parse(String raw) {
        // 1. JSON 읽기: JSON이 아니면 예외를 던진다.
        JsonNode root;
        try {
            root = jsonMapper.readTree(raw);
        } catch (JacksonException e) {
            log.warn("[리포트 코멘트 생성] AI 응답이 JSON이 아님: {}", e.getOriginalMessage());
            throw new AiException(AiErrorCode.AI_CALL_FAILED);
        }

        // 2. comment 확인: 앞뒤 공백을 지우고, 비었거나 1,000자를 넘으면 실패
        String comment = text(root.path("comment"));
        if (comment.isEmpty() || comment.length() > MAX_COMMENT_LENGTH) {
            log.warn("[리포트 코멘트 생성] 코멘트가 비었거나 너무 김: length={}", comment.length());
            throw new AiException(AiErrorCode.AI_CALL_FAILED);
        }

        // 3. softenedSentences 모으기: 항목마다 original과 softened가 둘 다 있을 때만 담는다.
        List<SoftenedSentence> softened = new ArrayList<>();
        for (JsonNode node : root.path("softenedSentences")) {
            String original = text(node.path("original"));
            String softenedText = text(node.path("softened"));
            if (!original.isEmpty() && !softenedText.isEmpty()) {
                softened.add(new SoftenedSentence(original, softenedText));
            }
        }
        return new ReportCommentDraft(comment, List.copyOf(softened));
    }

    private static String text(JsonNode node) {
        return node.isString() ? node.asString().strip() : "";
    }
}
