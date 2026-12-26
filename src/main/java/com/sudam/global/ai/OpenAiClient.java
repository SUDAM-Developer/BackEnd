package com.sudam.global.ai;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.sudam.global.ai.exception.AiException;
import com.sudam.global.ai.exception.code.AiErrorCode;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.time.Duration;
import java.util.Base64;
import java.util.List;
import java.util.Optional;

@Slf4j
@Component
public class OpenAiClient implements AiClient {

    private static final String BASE_URL = "https://api.openai.com/v1";
    private static final ResponseFormat JSON_OBJECT = new ResponseFormat("json_object");
    private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(5);
    private static final String IMAGE_REASONING_EFFORT = "low";

    // 읽기 제한이 다르다: 글 생성은 timeout(AiRetry 전체 예산과 같은 20초), 이미지 입력은 image-timeout.
    private final RestClient textClient;
    private final RestClient imageClient;
    private final String model;
    private final boolean hasApiKey;

    // 생성자가 여럿이라 스프링이 쓸 생성자를 @Autowired로 지정
    @Autowired
    public OpenAiClient(@Value("${sudam.ai.openai.api-key}") String apiKey,
                        @Value("${sudam.ai.openai.model}") String model,
                        @Value("${sudam.ai.openai.timeout}") Duration timeout,
                        @Value("${sudam.ai.openai.image-timeout}") Duration imageTimeout) {
        this(clientOf(RestClient.builder().requestFactory(createRequestFactory(timeout)), apiKey),
                clientOf(RestClient.builder().requestFactory(createRequestFactory(imageTimeout)), apiKey),
                apiKey, model);
    }

    // 테스트에서 MockRestServiceServer를 붙인 빌더를 넘기려고 연 package-private 생성자. 글 · 이미지 호출이 같은 가짜 서버로 간다.
    // requestFactory를 여기서 건드리면 테스트가 끼운 가짜 factory를 덮어쓰므로 설정하지 않음
    OpenAiClient(RestClient.Builder builder, String apiKey, String model) {
        this(clientOf(builder, apiKey), clientOf(builder, apiKey), apiKey, model);
    }

    private OpenAiClient(RestClient textClient, RestClient imageClient, String apiKey, String model) {
        this.textClient = textClient;
        this.imageClient = imageClient;
        this.model = model;
        this.hasApiKey = StringUtils.hasText(apiKey);
    }

    private static RestClient clientOf(RestClient.Builder builder, String apiKey) {
        return builder
                .baseUrl(BASE_URL)
                .defaultHeader(HttpHeaders.AUTHORIZATION, "Bearer " + apiKey)
                .build();
    }

    private static SimpleClientHttpRequestFactory createRequestFactory(Duration timeout) {
        // setConnectTimeout = OpenAI 서버와 연결(TCP)을 맺기까지의 상한
        // setReadTimeout = '응답이 한 조각도 안 오는 시간'의 상한
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(CONNECT_TIMEOUT);
        requestFactory.setReadTimeout(timeout);
        return requestFactory;
    }

    @Override
    public String generate(String systemPrompt, String userPrompt) {
        return complete(textClient,
                List.of(new RequestMessage("system", systemPrompt), new RequestMessage("user", userPrompt)), null);
    }

    @Override
    public String generateFromImage(String systemPrompt, byte[] image, String mediaType) {
        // 이미지는 URL 대신 data URL(Base64)로 본문에 넣는다. 서버에 따로 올려 두지 않기 위해서다.
        String dataUrl = "data:" + mediaType + ";base64," + Base64.getEncoder().encodeToString(image);
        return complete(imageClient, List.of(new RequestMessage("system", systemPrompt),
                new RequestMessage("user", List.of(ContentPart.image(dataUrl)))), IMAGE_REASONING_EFFORT);
    }

    // 키 확인 → JSON 모드 호출 → 첫 번째 choice의 content. 텍스트 · 이미지 입력이 같이 쓴다.
    private String complete(RestClient client, List<RequestMessage> messages, String reasoningEffort) {
        if (!hasApiKey) {
            log.error("[AI 키 없음] OPENAI_API_KEY가 비어 있어 OpenAI를 호출하지 않음");
            throw new AiException(AiErrorCode.AI_CALL_FAILED);
        }

        ChatRequest request = new ChatRequest(model, messages, JSON_OBJECT, false, reasoningEffort);

        ChatResponse response;
        try {
            response = client.post()
                    .uri("/chat/completions")
                    .body(request)
                    .retrieve()
                    .body(ChatResponse.class);
        } catch (RestClientException e) {
            log.error("[AI 호출 실패] model={}", model, e);
            throw new AiException(AiErrorCode.AI_CALL_FAILED);
        }

        return extractContent(response).orElseThrow(() -> {
            log.error("[AI 빈 응답] model={}", model);
            return new AiException(AiErrorCode.AI_CALL_FAILED);
        });
    }

    private Optional<String> extractContent(ChatResponse response) {
        if (response == null || response.choices() == null || response.choices().isEmpty()) {
            return Optional.empty();
        }
        return Optional.ofNullable(response.choices().getFirst().message())
                .map(Message::content)
                .filter(content -> !content.isBlank());
    }

    // store: 생략하면 OpenAI 프로젝트 설정에 따라 요청 · 응답이 따로 저장될 수 있어 항상 false로 보낸다.
    private record ChatRequest(String model, List<RequestMessage> messages,
                               @JsonProperty("response_format") ResponseFormat responseFormat,
                               boolean store,
                               @JsonInclude(JsonInclude.Include.NON_NULL)
                               @JsonProperty("reasoning_effort") String reasoningEffort) {
    }

    // 요청 메시지. content는 글(String)이거나 이미지 같은 여러 조각(List<ContentPart>)이다.
    private record RequestMessage(String role, Object content) {
    }

    private record ContentPart(String type, @JsonProperty("image_url") ImageUrl imageUrl) {

        static ContentPart image(String url) {
            return new ContentPart("image_url", new ImageUrl(url));
        }
    }

    private record ImageUrl(String url) {
    }

    // 응답 메시지. 응답의 content는 항상 글이다.
    private record Message(String role, String content) {
    }

    private record ResponseFormat(String type) {
    }

    private record ChatResponse(List<Choice> choices) {
    }

    private record Choice(Message message) {
    }
}
