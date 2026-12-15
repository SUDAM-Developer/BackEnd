package com.sudam.domain.intro.service;

import com.sudam.domain.intro.enums.IntroSectionKey;
import com.sudam.global.ai.exception.AiException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

import java.util.Arrays;
import java.util.Map;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("IntroDraftParser AI 응답 해석")
class IntroDraftParserTest {

    private final IntroDraftParser parser = new IntroDraftParser(JsonMapper.builder().build());

    // 8칸이 모두 있는 응답. except 칸은 value로 바꾼다 (null이면 키를 뺀다).
    private static String response(IntroSectionKey except, String value) {
        String sections = Arrays.stream(IntroSectionKey.values())
                .filter(key -> key != except || value != null)
                .map(key -> "\"" + key.name() + "\": " + (key == except ? value : "\"  " + key.name() + " 본문 \""))
                .collect(Collectors.joining(", "));
        return "{\"sections\": {" + sections + ", \"EXTRA\": \"무시\"}, \"note\": 1}";
    }

    @Test
    @DisplayName("8칸 본문을 앞뒤 공백을 지워 꺼내고 모르는 키는 무시한다")
    void 정상() {
        // when
        Map<IntroSectionKey, String> bodies = parser.parse(response(null, null));

        // then
        assertThat(bodies).hasSize(8).containsEntry(IntroSectionKey.CARE, "CARE 본문");
    }

    @Test
    @DisplayName("칸이 빠지거나 비었거나 문자열이 아니면 AI503_1")
    void 칸_누락() {
        assertThatThrownBy(() -> parser.parse(response(IntroSectionKey.PROOF, null)))
                .isInstanceOf(AiException.class)
                .extracting("errorCode.code").isEqualTo("AI503_1");
        assertThatThrownBy(() -> parser.parse(response(IntroSectionKey.PROOF, "\"   \"")))
                .isInstanceOf(AiException.class);
        assertThatThrownBy(() -> parser.parse(response(IntroSectionKey.PROOF, "123")))
                .isInstanceOf(AiException.class);
    }

    @Test
    @DisplayName("JSON이 아니거나 sections가 없으면 AI503_1")
    void JSON_아님() {
        assertThatThrownBy(() -> parser.parse("소개서를 만들었어요")).isInstanceOf(AiException.class);
        assertThatThrownBy(() -> parser.parse("{\"HEADLINE\": \"a\"}")).isInstanceOf(AiException.class);
    }
}
