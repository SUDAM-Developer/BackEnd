package com.sudam.domain.report.service.draft;

import com.sudam.domain.report.entity.SoftenedSentence;
import com.sudam.global.exception.ProjectException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("ReportCommentDraftParser AI 응답 해석")
class ReportCommentDraftParserTest {

    private final ReportCommentDraftParser parser = new ReportCommentDraftParser(JsonMapper.builder().build());

    @Test
    @DisplayName("올바른 응답이면 코멘트(앞뒤 공백 제거)와 부드럽게 바꾼 문장을 꺼낸다")
    void 정상_응답() {
        // given
        String raw = """
                {"comment": "  9월에는 장문 독해에서 큰 변화가 있었습니다.  ",
                 "softenedSentences": [{"original": "숙제를 대충 해 옴", "softened": "숙제도 처음보다 꾸준해졌습니다."}]}
                """;

        // when
        ReportCommentDraft draft = parser.parse(raw);

        // then
        assertThat(draft.comment()).isEqualTo("9월에는 장문 독해에서 큰 변화가 있었습니다.");
        assertThat(draft.softenedSentences())
                .containsExactly(new SoftenedSentence("숙제를 대충 해 옴", "숙제도 처음보다 꾸준해졌습니다."));
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = {
            "JSON이 아닌 응답",
            "{\"comment\": \"   \"}",
            "{\"comment\": null}",
            "{\"softenedSentences\": []}"
    })
    @DisplayName("JSON이 아니거나 코멘트가 비었으면 AI503_1 예외가 발생한다")
    void 잘못된_응답(String raw) {
        // when & then
        assertThatThrownBy(() -> parser.parse(raw))
                .isInstanceOf(ProjectException.class)
                .extracting(e -> ((ProjectException) e).getErrorCode().getCode())
                .isEqualTo("AI503_1");
    }

    @Test
    @DisplayName("코멘트가 저장 제한 1,000자를 넘으면 AI503_1 예외가 발생한다")
    void 너무_긴_코멘트() {
        // given
        String raw = "{\"comment\": \"" + "가".repeat(1001) + "\"}";

        // when & then
        assertThatThrownBy(() -> parser.parse(raw))
                .isInstanceOf(ProjectException.class)
                .extracting(e -> ((ProjectException) e).getErrorCode().getCode())
                .isEqualTo("AI503_1");
    }

    @Test
    @DisplayName("짝이 안 맞는 부드럽게 바꾼 문장은 버리고 초안은 살린다")
    void 짝_안_맞는_문장_버림() {
        // given
        String raw = """
                {"comment": "코멘트",
                 "softenedSentences": [{"original": "메모만 있음"}, {"original": "메모", "softened": "문장"}, {"softened": "문장만 있음"}]}
                """;

        // when
        ReportCommentDraft draft = parser.parse(raw);

        // then
        assertThat(draft.comment()).isEqualTo("코멘트");
        assertThat(draft.softenedSentences()).containsExactly(new SoftenedSentence("메모", "문장"));
    }
}
