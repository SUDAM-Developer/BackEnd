package com.sudam.global.ai;

public interface AiClient {

    /***
     * 함수 기능: 시스템 프롬프트와 사용자 프롬프트로 AI 응답(JSON 문자열)을 받는다.
     * 외부 API 호출이라 최대 20초 걸리므로 트랜잭션 밖에서 부른다.
     * @param systemPrompt 역할 · 출력 형식 지시. JSON 모드라서 'JSON'이라는 단어가 들어 있어야 한다
     * @param userPrompt 생성에 쓸 입력값
     * @return 응답 JSON 문자열 (해석은 호출하는 쪽에서 한다)
     */
    String generate(String systemPrompt, String userPrompt);

    /***
     * 함수 기능: 시스템 프롬프트와 이미지 한 장으로 AI 응답(JSON 문자열)을 받는다 (이미지 속 글자 읽기 등).
     * 외부 API 호출이라 최대 20초 걸리므로 트랜잭션 밖에서 부른다.
     * @param systemPrompt 역할 · 출력 형식 지시. JSON 모드라서 'JSON'이라는 단어가 들어 있어야 한다
     * @param image 이미지 원본 바이트
     * @param mediaType 이미지 MIME 타입 ('image/png', 'image/jpeg'). 호출하는 쪽이 파일 앞 바이트로 확인한 값을 넘긴다
     * @return 응답 JSON 문자열 (해석은 호출하는 쪽에서 한다)
     */
    String generateFromImage(String systemPrompt, byte[] image, String mediaType);
}
