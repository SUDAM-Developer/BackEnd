package com.sudam.domain.consult.service.memo;

import com.sudam.domain.consult.dto.response.ConsultMemoExtractionResponse;
import com.sudam.domain.consult.exception.ConsultException;
import com.sudam.domain.consult.exception.code.ConsultErrorCode;
import com.sudam.global.ai.AiClient;
import com.sudam.global.ai.exception.AiException;
import com.sudam.global.ai.exception.code.AiErrorCode;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;

/**
 * T-26 상담 메모 [상담 카톡 캡처로 채우기]. 캡처 이미지를 AI(비전)로 읽어 대화 원문을 돌려준다.
 * 저장하지 않는다 — 프론트가 메모란에 넣고, 저장은 상담 학생 저장 · 수정 API가 한다.
 * AI 호출이 최대 20초라 트랜잭션을 걸지 않는다 (DB를 쓰지 않는다).
 * 원문이 그대로 필요해서 AiRetry · AiTextGuard(플랫폼 이름 · 이모지 지움)는 쓰지 않는다.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ConsultMemoExtractionService {

    // 상담 메모 상한 (ConsultStudentRequest.consultMemo @Size(max = 2000))
    static final int MAX_LENGTH = 2000;

    private final AiClient aiClient;
    private final JsonMapper jsonMapper;

    /***
     * 함수 기능: 캡처 이미지에서 대화 원문을 읽는다. 2,000자를 넘으면 앞에서부터 2,000자까지만 돌려준다.
     * @param image multipart 'image' 파트 (없으면 null)
     * @return 대화 원문
     * @throws ConsultException 파일이 없거나 비었거나 PNG · JPEG가 아님(400_1), 읽은 글자가 없음(400_2)
     * @throws AiException AI 호출 실패 · 응답이 JSON이 아님(AI503_1)
     */
    public ConsultMemoExtractionResponse extract(MultipartFile image) {
        byte[] bytes = readBytes(image);
        CaptureImageType type = CaptureImageType.detect(bytes)
                .orElseThrow(() -> new ConsultException(ConsultErrorCode.CAPTURE_IMAGE_INVALID));

        String raw = aiClient.generateFromImage(ConsultMemoPrompt.system(), bytes, type.getMediaType());
        String text = truncate(parse(raw).strip());
        if (text.isEmpty()) {
            throw new ConsultException(ConsultErrorCode.CAPTURE_TEXT_NOT_FOUND);
        }

        // 캡처 · 읽은 글에는 실명 · 연락처가 있을 수 있어 크기와 글자 수만 남긴다.
        log.info("[상담 메모 추출] type={}, bytes={}, length={}", type, bytes.length, text.length());
        return new ConsultMemoExtractionResponse(text);
    }

    private static byte[] readBytes(MultipartFile image) {
        if (image == null || image.isEmpty()) {
            throw new ConsultException(ConsultErrorCode.CAPTURE_IMAGE_INVALID);
        }
        try {
            return image.getBytes();
        } catch (IOException e) {
            // 업로드 중 연결이 끊기는 등 파일을 끝까지 받지 못한 경우다.
            log.warn("[상담 메모 추출] 업로드 파일을 읽지 못함: {}", e.toString());
            throw new ConsultException(ConsultErrorCode.CAPTURE_IMAGE_INVALID);
        }
    }

    // 응답 모양: {"text": "..."}. JSON이 아니거나 text가 글이 아니면 AI 실패와 같게 본다.
    private String parse(String raw) {
        JsonNode node;
        try {
            node = jsonMapper.readTree(raw).path("text");
        } catch (JacksonException e) {
            // 응답 본문은 대화 원문이라 남기지 않는다.
            log.warn("[상담 메모 추출] AI 응답이 JSON이 아님: {}", e.getOriginalMessage());
            throw new AiException(AiErrorCode.AI_CALL_FAILED);
        }
        if (!node.isString()) {
            log.warn("[상담 메모 추출] AI 응답에 text가 없음");
            throw new AiException(AiErrorCode.AI_CALL_FAILED);
        }
        return node.asString();
    }

    // 상담 메모 검증(@Size)은 UTF-16 길이로 센다. 그 길이로 자르되, 이모지 같은 서로게이트 쌍은 가르지 않는다.
    private static String truncate(String text) {
        if (text.length() <= MAX_LENGTH) {
            return text;
        }
        int end = Character.isHighSurrogate(text.charAt(MAX_LENGTH - 1)) ? MAX_LENGTH - 1 : MAX_LENGTH;
        return text.substring(0, end).stripTrailing();
    }
}
