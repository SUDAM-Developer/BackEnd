package com.sudam.global.ai;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.sudam.global.ai.exception.AiException;
import com.sudam.global.ai.exception.code.AiErrorCode;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.time.Duration;
import java.util.List;
import java.util.Optional;

@Slf4j
@Component
public class OpenAiClient implements AiClient {

    private static final String BASE_URL = "https://api.openai.com/v1";
    private static final ResponseFormat JSON_OBJECT = new ResponseFormat("json_object");
    private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(5);

    private final RestClient restClient;
    private final String model;

    public OpenAiClient(@Value("${sudam.ai.openai.api-key}") String apiKey,
                        @Value("${sudam.ai.openai.model}") String model,
                        @Value("${sudam.ai.openai.timeout}") Duration timeout) {

        // setConnectTimeout = OpenAI 서버와 연결(TCP)을 맺기까지의 상한
        // setReadTimeout = '응답이 한 조각도 안 오는 시간'의 상한
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(CONNECT_TIMEOUT);
        requestFactory.setReadTimeout(timeout);

        this.restClient = RestClient.builder()
                .baseUrl(BASE_URL)
                .defaultHeader(HttpHeaders.AUTHORIZATION, "Bearer " + apiKey)
                .requestFactory(requestFactory)
                .build();
        this.model = model;
    }

    @Override
    public String generate(String systemPrompt, String userPrompt) {
        ChatRequest request = new ChatRequest(model,
                List.of(new Message("system", systemPrompt), new Message("user", userPrompt)),
                JSON_OBJECT);

        ChatResponse response;
        try {
            response = restClient.post()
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

    private record ChatRequest(String model, List<Message> messages,
                               @JsonProperty("response_format") ResponseFormat responseFormat) {
    }

    private record Message(String role, String content) {
    }

    private record ResponseFormat(String type) {
    }

    private record ChatResponse(List<Choice> choices) {
    }

    private record Choice(Message message) {
    }
}
