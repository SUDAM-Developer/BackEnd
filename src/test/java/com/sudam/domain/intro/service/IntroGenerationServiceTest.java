package com.sudam.domain.intro.service;

import com.sudam.domain.intro.IntroFixtures;
import com.sudam.domain.intro.dto.response.IntroResponse;
import com.sudam.domain.intro.enums.IntroSectionKey;
import com.sudam.domain.intro.exception.IntroException;
import com.sudam.domain.intro.exception.code.IntroErrorCode;
import com.sudam.domain.user.enums.Subject;
import com.sudam.global.ai.AiClient;
import com.sudam.global.ai.exception.AiException;
import com.sudam.global.ai.exception.code.AiErrorCode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import tools.jackson.databind.json.JsonMapper;

import java.util.Arrays;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;

@ExtendWith(MockitoExtension.class)
@DisplayName("IntroGenerationService 소개서 AI 생성 흐름")
class IntroGenerationServiceTest {

    private static final Long TEACHER_ID = 1L;
    private static final IntroPromptInput INPUT = new IntroPromptInput(Set.of(Subject.ENGLISH), null,
            "이화여대 영어교육과", IntroFixtures.inputs(), null);
    private static final String GOOD_RESPONSE = "{\"sections\": {" + Arrays.stream(IntroSectionKey.values())
            .map(key -> "\"" + key.name() + "\": \"" + key.name() + " 본문\"")
            .collect(Collectors.joining(", ")) + "}}";

    @Mock private IntroGenerationStore store;
    @Mock private IntroService introService;

    /** 받은 프롬프트를 남기고 정해 둔 응답(또는 예외)을 돌려주는 가짜 AI. */
    private static final class RecordingAiClient implements AiClient {
        private String response;
        private RuntimeException failure;
        private String lastSystemPrompt;
        private String lastUserPrompt;

        @Override
        public String generate(String systemPrompt, String userPrompt) {
            this.lastSystemPrompt = systemPrompt;
            this.lastUserPrompt = userPrompt;
            if (failure != null) {
                throw failure;
            }
            return response;
        }
    }

    private RecordingAiClient aiClient;
    private IntroGenerationService service;

    @BeforeEach
    void setUp() {
        aiClient = new RecordingAiClient();
        service = new IntroGenerationService(store, aiClient, new IntroDraftParser(JsonMapper.builder().build()),
                introService);
    }

    @Test
    @DisplayName("성공하면 시작 → AI 호출 → 8칸 저장 → 화면 조회 순서로 가고, 프롬프트에 입력이 들어간다")
    void 성공() {
        // given
        IntroResponse screen = mock(IntroResponse.class);
        given(store.start(TEACHER_ID)).willReturn(INPUT);
        given(introService.get(TEACHER_ID)).willReturn(screen);
        aiClient.response = GOOD_RESPONSE;

        // when
        IntroResponse response = service.generate(TEACHER_ID);

        // then
        assertThat(response).isSameAs(screen);
        assertThat(aiClient.lastSystemPrompt).contains("JSON");
        assertThat(aiClient.lastUserPrompt).contains("이화여대 영어교육과");
        then(store).should().complete(eq(TEACHER_ID),
                argThat((Map<IntroSectionKey, String> bodies) ->
                        bodies.size() == 8 && "CARE 본문".equals(bodies.get(IntroSectionKey.CARE))));
        then(store).should(never()).fail(anyLong());
    }

    @Test
    @DisplayName("AI가 실패하면 FAILED로 남기고 AI503_1을 그대로 던진다")
    void AI_실패() {
        // given
        given(store.start(TEACHER_ID)).willReturn(INPUT);
        aiClient.failure = new AiException(AiErrorCode.AI_CALL_FAILED);

        // when & then
        assertThatThrownBy(() -> service.generate(TEACHER_ID))
                .isInstanceOf(AiException.class)
                .extracting("errorCode.code").isEqualTo("AI503_1");
        then(store).should().fail(TEACHER_ID);
        then(store).should(never()).complete(anyLong(), anyMap());
    }

    @Test
    @DisplayName("응답에 칸이 빠지면 FAILED로 남기고 AI503_1")
    void 응답_해석_실패() {
        // given
        given(store.start(TEACHER_ID)).willReturn(INPUT);
        aiClient.response = "{\"sections\": {\"HEADLINE\": \"한 줄\"}}";

        // when & then
        assertThatThrownBy(() -> service.generate(TEACHER_ID)).isInstanceOf(AiException.class);
        then(store).should().fail(TEACHER_ID);
        then(store).should(never()).complete(anyLong(), anyMap());
    }

    @Test
    @DisplayName("예상 못 한 오류도 PENDING으로 남기지 않고 FAILED + AI503_1로 바꾼다")
    void 예상_못_한_오류() {
        // given
        given(store.start(TEACHER_ID)).willReturn(INPUT);
        aiClient.failure = new IllegalStateException("boom");

        // when & then
        assertThatThrownBy(() -> service.generate(TEACHER_ID))
                .isInstanceOf(AiException.class)
                .extracting("errorCode.code").isEqualTo("AI503_1");
        then(store).should().fail(TEACHER_ID);
    }

    @Test
    @DisplayName("시작에서 막히면(생성 중 409) AI를 부르지 않고 FAILED로도 바꾸지 않는다")
    void 시작_실패() {
        // given
        given(store.start(TEACHER_ID)).willThrow(new IntroException(IntroErrorCode.INTRO_GENERATING));

        // when & then
        assertThatThrownBy(() -> service.generate(TEACHER_ID)).isInstanceOf(IntroException.class);
        assertThat(aiClient.lastUserPrompt).isNull();
        then(store).should(never()).fail(anyLong());
    }
}
