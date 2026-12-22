package com.sudam.domain.curriculum.service;

import com.sudam.domain.curriculum.CurriculumFixtures;
import com.sudam.domain.curriculum.dto.response.CurriculumResponse;
import com.sudam.domain.curriculum.exception.CurriculumException;
import com.sudam.domain.curriculum.exception.code.CurriculumErrorCode;
import com.sudam.global.ai.AiClient;
import com.sudam.global.ai.AiRetry;
import com.sudam.global.ai.exception.AiException;
import com.sudam.global.ai.exception.code.AiErrorCode;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import tools.jackson.databind.json.JsonMapper;

import java.time.Clock;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;

@ExtendWith(MockitoExtension.class)
@DisplayName("CurriculumGenerationService 커리큘럼 AI 생성 흐름")
class CurriculumGenerationServiceTest {

    private static final Long TEACHER_ID = 1L;
    private static final Long CONSULT_ID = 12L;
    private static final Long CURRICULUM_ID = 30L;
    private static final String GOOD = "{\"stages\":["
            + "{\"name\":\"진단\",\"content\":\"약한 단원 찾기\"},{\"name\":\"유형\",\"content\":\"쎈 유형\"},"
            + "{\"name\":\"기출\",\"content\":\"학교 기출\"},{\"name\":\"직전\",\"content\":\"실전 모의\"}],"
            + "\"mainTextbooks\":[\"개념원리 중2\",\"RPM 중2\"],\"subTextbook\":\"쎈 중2\"}";

    @Mock private CurriculumGenerationStore store;
    @Mock private CurriculumService curriculumService;

    /** 받은 프롬프트를 남기고 정해 둔 응답(또는 예외)을 돌려주는 가짜 AI. */
    private static final class RecordingAiClient implements AiClient {
        private String response;
        private RuntimeException failure;
        private String lastUserPrompt;
        private int calls;

        @Override
        public String generate(String systemPrompt, String userPrompt) {
            this.calls++;
            this.lastUserPrompt = userPrompt;
            if (failure != null) {
                throw failure;
            }
            return response;
        }

        // 이 서비스는 이미지 입력을 쓰지 않는다.
        @Override
        public String generateFromImage(String systemPrompt, byte[] image, String mediaType) {
            throw new UnsupportedOperationException();
        }
    }

    private RecordingAiClient aiClient;
    private CurriculumGenerationService service;
    private final AiRetry aiRetry = new AiRetry(Clock.systemUTC());

    @BeforeEach
    void setUp() {
        aiClient = new RecordingAiClient();
        service = new CurriculumGenerationService(store, aiClient,
                new CurriculumDraftParser(JsonMapper.builder().build()), curriculumService,
                new CurriculumReferenceCatalog(List.of()), aiRetry);
    }

    @AfterEach
    void tearDown() {
        aiRetry.destroy();
    }

    private void started() {
        CurriculumInput input = CurriculumFixtures.input("박도윤 어머님이 실수가 많대요");
        given(store.start(TEACHER_ID, CONSULT_ID)).willReturn(new CurriculumGenerationStore.Started(CURRICULUM_ID,
                input, CurriculumRule.plan(input, 45000)));
    }

    @Test
    @DisplayName("성공하면 시작 → AI → 끝(학생 이름으로 이용권) → 화면 조회 순서이고, 프롬프트에 학생 이름은 없다")
    void 성공() {
        // given
        started();
        aiClient.response = GOOD;
        CurriculumResponse screen = mock(CurriculumResponse.class);
        given(curriculumService.get(TEACHER_ID, CURRICULUM_ID)).willReturn(screen);

        // when
        CurriculumResponse response = service.generate(TEACHER_ID, CONSULT_ID);

        // then
        assertThat(response).isSameAs(screen);
        assertThat(aiClient.lastUserPrompt).contains("학생 어머님이 실수가 많대요").doesNotContain("박도윤");
        then(store).should().complete(eq(TEACHER_ID), eq(CURRICULUM_ID), any(),
                argThat(draft -> draft.stages().size() == 4 && draft.subTextbook().equals("쎈 중2")), eq("박도윤"));
        then(store).should(never()).fail(anyLong());
    }


    @Test
    @DisplayName("교재가 기본표 · 교재 후보 밖이면 한 번 다시 만들고, 그래도 밖이면 기본표 교재로 바꿔 저장한다 (실패 아님)")
    void 교재_허용_목록_밖() {
        // given
        started();
        aiClient.response = GOOD.replace("\"RPM 중2\"", "\"지어낸 교재 😀\"");
        given(curriculumService.get(TEACHER_ID, CURRICULUM_ID)).willReturn(mock(CurriculumResponse.class));

        // when
        service.generate(TEACHER_ID, CONSULT_ID);

        // then
        assertThat(aiClient.calls).isEqualTo(2);
        assertThat(aiClient.lastUserPrompt).contains("교재 '지어낸 교재 😀'는 교재 후보 · 기본표에 없음");
        then(store).should().complete(eq(TEACHER_ID), eq(CURRICULUM_ID), any(),
                argThat(draft -> draft.mainTextbooks().equals(List.of("개념원리 중2", "RPM 중2"))), eq("박도윤"));
        then(store).should(never()).fail(anyLong());
    }
    @Test
    @DisplayName("AI가 실패하면 FAILED로 남기고 AI503_1을 던지며 끝내기(이용권 사용)는 하지 않는다")
    void AI_실패() {
        // given
        started();
        aiClient.failure = new AiException(AiErrorCode.AI_CALL_FAILED);

        // when & then
        assertThatThrownBy(() -> service.generate(TEACHER_ID, CONSULT_ID))
                .isInstanceOf(AiException.class)
                .extracting("errorCode.code").isEqualTo("AI503_1");
        then(store).should().fail(CURRICULUM_ID);
        then(store).should(never()).complete(anyLong(), anyLong(), any(), any(), anyString());
    }

    @Test
    @DisplayName("응답 단계 수가 다르거나 예상 못 한 오류면 FAILED + AI503_1")
    void 해석_실패_예상_못_한_오류() {
        // given
        started();
        aiClient.response = "{\"stages\":[]}";

        // when & then
        assertThatThrownBy(() -> service.generate(TEACHER_ID, CONSULT_ID)).isInstanceOf(AiException.class);

        aiClient.failure = new IllegalStateException("boom");
        assertThatThrownBy(() -> service.generate(TEACHER_ID, CONSULT_ID))
                .isInstanceOf(AiException.class)
                .extracting("errorCode.code").isEqualTo("AI503_1");
        then(store).should(org.mockito.Mockito.times(2)).fail(CURRICULUM_ID);
    }

    @Test
    @DisplayName("끝내기에서 이용권이 없어졌으면 FAILED로 남기고 402_1을 그대로 던진다")
    void 끝내기_이용권_소진() {
        // given
        started();
        aiClient.response = GOOD;
        willThrow(new CurriculumException(CurriculumErrorCode.PASS_REQUIRED)).given(store)
                .complete(anyLong(), anyLong(), any(), any(), anyString());

        // when & then
        assertThatThrownBy(() -> service.generate(TEACHER_ID, CONSULT_ID))
                .isInstanceOf(CurriculumException.class)
                .extracting("errorCode.code").isEqualTo("CURRICULUM402_1");
        then(store).should().fail(CURRICULUM_ID);
    }

    @Test
    @DisplayName("시작에서 막히면(402 · 409) AI를 부르지 않는다")
    void 시작_실패() {
        // given
        given(store.start(TEACHER_ID, CONSULT_ID))
                .willThrow(new CurriculumException(CurriculumErrorCode.PASS_PAYMENT_PENDING));

        // when & then
        assertThatThrownBy(() -> service.generate(TEACHER_ID, CONSULT_ID)).isInstanceOf(CurriculumException.class);
        assertThat(aiClient.lastUserPrompt).isNull();
        then(store).should(never()).fail(anyLong());
    }
}
