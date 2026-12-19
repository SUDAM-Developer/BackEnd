package com.sudam.domain.curriculum.service;

import com.sudam.domain.curriculum.CurriculumFixtures;
import com.sudam.global.ai.exception.AiException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("CurriculumDraftParser AI 응답 해석")
class CurriculumDraftParserTest {

    private final CurriculumDraftParser parser = new CurriculumDraftParser(JsonMapper.builder().build());
    private final CurriculumPlan plan = CurriculumFixtures.plan();

    private static String stages(int count) {
        StringBuilder sb = new StringBuilder("[");
        for (int i = 1; i <= count; i++) {
            sb.append(i > 1 ? "," : "").append("{\"name\":\" 단계").append(i)
                    .append(" \",\"content\":\"내용").append(i).append("\",\"progressText\":\"\"}");
        }
        return sb.append("]").toString();
    }

    @Test
    @DisplayName("단계 · 교재를 꺼내고, 빈 진도는 null, 앞뒤 공백은 지운다")
    void 정상() {
        // when
        CurriculumDraft draft = parser.parse("{\"stages\":" + stages(4)
                + ",\"mainTextbooks\":[\"개념원리 중2\",\"RPM 중2\"],\"subTextbook\":\"쎈 중2\",\"extra\":1}", plan);

        // then
        assertThat(draft.stages()).hasSize(4);
        assertThat(draft.stages().get(0).name()).isEqualTo("단계1");
        assertThat(draft.stages().get(0).progressText()).isNull();
        assertThat(draft.mainTextbooks()).containsExactly("개념원리 중2", "RPM 중2");
        assertThat(draft.subTextbook()).isEqualTo("쎈 중2");
    }

    @Test
    @DisplayName("교재가 모자라거나 없으면 기본표로 채우고, 길면 20자로 자른다")
    void 교재_채움() {
        // when
        CurriculumDraft draft = parser.parse("{\"stages\":" + stages(4)
                + ",\"mainTextbooks\":[\"아주아주아주아주아주아주아주아주 긴 교재 이름\"]}", plan);

        // then
        assertThat(draft.mainTextbooks()).hasSize(2);
        assertThat(draft.mainTextbooks().get(0)).hasSizeLessThanOrEqualTo(20);
        assertThat(draft.mainTextbooks().get(1)).isEqualTo("개념원리 중2");
        assertThat(draft.subTextbook()).isEqualTo("쎈 중2");
    }

    @ParameterizedTest(name = "{0} → {1}")
    @CsvSource(delimiter = '|', value = {
            "진단 테스트,개념 정리|진단 테스트, 개념 정리",
            "진단, 개념|진단, 개념",
            "수업료 1,000원|수업료 1,000원",
            "쎈,RPM|쎈, RPM",
            "끝,|끝,",
    })
    @DisplayName("쉼표 뒤가 붙어 있으면 한 칸 띄우고, 이미 띄웠거나 숫자(1,000)면 그대로 둔다")
    void 쉼표_띄어쓰기(String raw, String expected) {
        // when & then
        assertThat(CurriculumDraftParser.spaceAfterComma(raw)).isEqualTo(expected);
    }

    @Test
    @DisplayName("AI 단계 내용 · 진도의 붙어 쓴 쉼표는 띄워서 저장한다")
    void 쉼표_띄어쓰기_적용() {
        // given
        String stagesJson = stages(4).replace("\"content\":\"내용1\"", "\"content\":\"진단 테스트,약한 단원 찾기\"");

        // when
        CurriculumDraft draft = parser.parse("{\"stages\":" + stagesJson + "}", plan);

        // then
        assertThat(draft.stages().get(0).content()).isEqualTo("진단 테스트, 약한 단원 찾기");
    }

    @Test
    @DisplayName("단계 수가 다르거나 이름 · 내용이 비거나 JSON이 아니면 AI503_1")
    void 실패() {
        assertThatThrownBy(() -> parser.parse("{\"stages\":" + stages(3) + "}", plan))
                .isInstanceOf(AiException.class)
                .extracting("errorCode.code").isEqualTo("AI503_1");
        assertThatThrownBy(() -> parser.parse("{\"stages\":[{\"name\":\"a\",\"content\":\" \"},{},{},{}]}", plan))
                .isInstanceOf(AiException.class);
        assertThatThrownBy(() -> parser.parse("커리큘럼입니다", plan)).isInstanceOf(AiException.class);
        assertThatThrownBy(() -> parser.parse("{\"stages\":{}}", plan)).isInstanceOf(AiException.class);
    }
}
