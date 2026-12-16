package com.sudam.domain.intro.service;

import com.sudam.domain.intro.enums.IntroSectionKey;
import com.sudam.global.ai.exception.AiException;
import com.sudam.global.ai.exception.code.AiErrorCode;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.util.EnumMap;
import java.util.Map;

/**
 * AI 응답 JSON에서 8칸 본문을 꺼낸다. 칸이 하나라도 빠지거나 비면 생성 실패로 본다 (AI503_1).
 * 길이는 검사하지 않는다 — 프롬프트로 맞추고, 1,000자 제한은 사람이 고칠 때만 건다.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class IntroDraftParser {

    private final JsonMapper jsonMapper;

    /***
     * 함수 기능: 응답 문자열을 칸 키 → 본문으로 바꾼다. 모르는 키는 무시한다.
     * @param raw AiClient가 돌려준 JSON 문자열
     * @return 8칸 본문 (앞뒤 공백 제거)
     * @throws AiException JSON이 아니거나 칸이 빠진 경우
     */
    public Map<IntroSectionKey, String> parse(String raw) {
        JsonNode sections;
        try {
            sections = jsonMapper.readTree(raw).path("sections");
        } catch (JacksonException e) {
            // 응답 본문은 남기지 않는다. 길고, 다시 만들면 볼 수 있다.
            log.warn("[소개서 생성] AI 응답이 JSON이 아님: {}", e.getOriginalMessage());
            throw new AiException(AiErrorCode.AI_CALL_FAILED);
        }

        Map<IntroSectionKey, String> bodies = new EnumMap<>(IntroSectionKey.class);
        for (IntroSectionKey key : IntroSectionKey.values()) {
            JsonNode node = sections.path(key.name());
            String body = node.isString() ? node.asString().strip() : "";
            if (body.isEmpty()) {
                log.warn("[소개서 생성] AI 응답에 칸이 없음: {}", key);
                throw new AiException(AiErrorCode.AI_CALL_FAILED);
            }
            bodies.put(key, body);
        }
        return bodies;
    }
}
