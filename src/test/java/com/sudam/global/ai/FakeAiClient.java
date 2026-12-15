package com.sudam.global.ai;

// 테스트용 가짜 AiClient. OpenAI를 부르지 않고 생성할 때 넣은 응답을 그대로 돌려준다
public class FakeAiClient implements AiClient {

    private final String response;

    public FakeAiClient(String response) {
        this.response = response;
    }

    @Override
    public String generate(String systemPrompt, String userPrompt) {
        return response;
    }
}
