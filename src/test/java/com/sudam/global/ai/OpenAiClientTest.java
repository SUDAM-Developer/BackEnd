package com.sudam.global.ai;

import com.sudam.global.ai.exception.AiException;
import com.sudam.global.exception.ProjectException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

@DisplayName("OpenAiClient 호출 · 응답 처리")
class OpenAiClientTest {

    private static final String API_KEY = "test-key";
    private static final String MODEL = "test-model";
    private static final String CHAT_COMPLETIONS_URL = "https://api.openai.com/v1/chat/completions";

    private MockRestServiceServer server;
    private OpenAiClient openAiClient;

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder();
        server = MockRestServiceServer.bindTo(builder).build();
        openAiClient = new OpenAiClient(builder, API_KEY, MODEL);
    }

    @Test
    @DisplayName("정상 응답이면 첫 번째 choice의 content를 돌려주고, 모르는 필드는 무시한다")
    void 정상_응답() {
        // given
        // 실제 OpenAI 응답 모양. id · usage · refusal · annotations 등은 응답 record에 없는 필드다
        String responseBody = """
                {
                  "id": "chatcmpl-abc123",
                  "object": "chat.completion",
                  "created": 1765843200,
                  "model": "test-model",
                  "choices": [
                    {
                      "index": 0,
                      "message": {
                        "role": "assistant",
                        "content": "{\\"title\\":\\"소개서\\"}",
                        "refusal": null,
                        "annotations": []
                      },
                      "logprobs": null,
                      "finish_reason": "stop"
                    }
                  ],
                  "usage": {
                    "prompt_tokens": 20,
                    "completion_tokens": 5,
                    "total_tokens": 25
                  },
                  "system_fingerprint": "fp_abc123"
                }
                """;
        String expectedRequestBody = """
                {
                  "model": "test-model",
                  "messages": [
                    {"role": "system", "content": "시스템 프롬프트"},
                    {"role": "user", "content": "사용자 프롬프트"}
                  ],
                  "response_format": {"type": "json_object"},
                  "store": false
                }
                """;
        server.expect(requestTo(CHAT_COMPLETIONS_URL))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header(HttpHeaders.AUTHORIZATION, "Bearer " + API_KEY))
                .andExpect(content().json(expectedRequestBody, JsonCompareMode.STRICT))
                .andRespond(withSuccess(responseBody, MediaType.APPLICATION_JSON));

        // when
        String result = openAiClient.generate("시스템 프롬프트", "사용자 프롬프트");

        // then
        assertThat(result).isEqualTo("{\"title\":\"소개서\"}");
        server.verify();
    }

    @ParameterizedTest(name = "{0}")
    @EnumSource(value = HttpStatus.class, names = {"UNAUTHORIZED", "TOO_MANY_REQUESTS", "INTERNAL_SERVER_ERROR"})
    @DisplayName("OpenAI가 4xx · 5xx로 응답하면 AI503_1 예외가 발생한다")
    void 에러_응답(HttpStatus status) {
        // given
        server.expect(requestTo(CHAT_COMPLETIONS_URL))
                .andRespond(withStatus(status)
                        .contentType(MediaType.APPLICATION_JSON)
                        .body("{\"error\":{\"message\":\"error\"}}"));

        // when & then
        assertThatThrownBy(() -> openAiClient.generate("시스템 프롬프트", "사용자 프롬프트"))
                .isInstanceOf(AiException.class)
                .extracting(e -> ((ProjectException) e).getErrorCode().getCode())
                .isEqualTo("AI503_1");
        server.verify();
    }

    @ParameterizedTest(name = "키 = ''{0}''")
    @NullAndEmptySource
    @ValueSource(strings = " ")
    @DisplayName("API 키가 비어 있으면 OpenAI를 호출하지 않고 AI503_1 예외가 발생한다")
    void API_키_없음(String apiKey) {
        // given
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer noKeyServer = MockRestServiceServer.bindTo(builder).build();
        OpenAiClient noKeyClient = new OpenAiClient(builder, apiKey, MODEL);

        // when & then
        assertThatThrownBy(() -> noKeyClient.generate("시스템 프롬프트", "사용자 프롬프트"))
                .isInstanceOf(AiException.class)
                .extracting(e -> ((ProjectException) e).getErrorCode().getCode())
                .isEqualTo("AI503_1");
        // 기대한 요청이 없으므로, 요청이 한 번이라도 나갔다면 여기서 실패한다
        noKeyServer.verify();
    }

    @Test
    @DisplayName("choices가 비어 있으면 AI503_1 예외가 발생한다")
    void 빈_choices() {
        // given
        server.expect(requestTo(CHAT_COMPLETIONS_URL))
                .andRespond(withSuccess("{\"id\":\"chatcmpl-abc123\",\"choices\":[]}", MediaType.APPLICATION_JSON));

        // when & then
        assertThatThrownBy(() -> openAiClient.generate("시스템 프롬프트", "사용자 프롬프트"))
                .isInstanceOf(AiException.class)
                .extracting(e -> ((ProjectException) e).getErrorCode().getCode())
                .isEqualTo("AI503_1");
        server.verify();
    }

    @Test
    @DisplayName("이미지 입력은 user content를 image_url 조각 배열로, 이미지를 data URL(Base64)로 보낸다")
    void 이미지_요청() {
        // given
        byte[] image = {(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A};
        String expectedRequestBody = """
                {
                  "model": "test-model",
                  "messages": [
                    {"role": "system", "content": "시스템 프롬프트"},
                    {"role": "user", "content": [
                      {"type": "image_url", "image_url": {"url": "data:image/png;base64,iVBORw0KGgo="}}
                    ]}
                  ],
                  "response_format": {"type": "json_object"},
                  "store": false,
                  "reasoning_effort": "low"
                }
                """;
        server.expect(requestTo(CHAT_COMPLETIONS_URL))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header(HttpHeaders.AUTHORIZATION, "Bearer " + API_KEY))
                .andExpect(content().json(expectedRequestBody, JsonCompareMode.STRICT))
                .andRespond(withSuccess("""
                        {"choices": [{"message": {"role": "assistant", "content": "{\\"text\\":\\"어머님: 안녕하세요\\"}"}}]}
                        """, MediaType.APPLICATION_JSON));

        // when
        String result = openAiClient.generateFromImage("시스템 프롬프트", image, "image/png");

        // then
        assertThat(result).isEqualTo("{\"text\":\"어머님: 안녕하세요\"}");
        server.verify();
    }

    @Test
    @DisplayName("이미지 입력도 OpenAI가 에러로 응답하면 AI503_1 예외가 발생한다")
    void 이미지_에러_응답() {
        // given
        server.expect(requestTo(CHAT_COMPLETIONS_URL))
                .andRespond(withStatus(HttpStatus.BAD_REQUEST)
                        .contentType(MediaType.APPLICATION_JSON)
                        .body("{\"error\":{\"message\":\"invalid image\"}}"));

        // when & then
        assertThatThrownBy(() -> openAiClient.generateFromImage("시스템 프롬프트", new byte[]{1, 2, 3}, "image/png"))
                .isInstanceOf(AiException.class)
                .extracting(e -> ((ProjectException) e).getErrorCode().getCode())
                .isEqualTo("AI503_1");
        server.verify();
    }

    @Test
    @DisplayName("이미지 입력도 API 키가 비어 있으면 OpenAI를 호출하지 않고 AI503_1 예외가 발생한다")
    void 이미지_API_키_없음() {
        // given
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer noKeyServer = MockRestServiceServer.bindTo(builder).build();
        OpenAiClient noKeyClient = new OpenAiClient(builder, "", MODEL);

        // when & then
        assertThatThrownBy(() -> noKeyClient.generateFromImage("시스템 프롬프트", new byte[]{1, 2, 3}, "image/png"))
                .isInstanceOf(AiException.class)
                .extracting(e -> ((ProjectException) e).getErrorCode().getCode())
                .isEqualTo("AI503_1");
        noKeyServer.verify();
    }
}
