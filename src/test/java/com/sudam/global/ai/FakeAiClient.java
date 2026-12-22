package com.sudam.global.ai;

import lombok.Getter;

// 테스트용 가짜 AiClient. OpenAI를 부르지 않고 생성할 때 넣은 응답을 그대로 돌려준다.
public class FakeAiClient implements AiClient {

    private final String response;

    @Getter
    private String lastSystemPrompt;

    @Getter
    private String lastUserPrompt;

    @Getter
    private byte[] lastImage;

    @Getter
    private String lastMediaType;

    public FakeAiClient(String response) {
        this.response = response;
    }

    @Override
    public String generate(String systemPrompt, String userPrompt) {
        this.lastSystemPrompt = systemPrompt;
        this.lastUserPrompt = userPrompt;
        return response;
    }

    @Override
    public String generateFromImage(String systemPrompt, byte[] image, String mediaType) {
        this.lastSystemPrompt = systemPrompt;
        this.lastImage = image;
        this.lastMediaType = mediaType;
        return response;
    }
}
