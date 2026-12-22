package com.sudam.domain.consult.dto.response;

/**
 * 상담 카톡 캡처에서 읽은 대화 원문 (T-26 [상담 카톡 캡처로 채우기]). 저장하지 않는다.
 * @param text 대화 원문. 앞뒤 공백을 지웠고 상담 메모 상한(2,000자)을 넘지 않는다
 */
public record ConsultMemoExtractionResponse(String text) {
}
