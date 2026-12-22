package com.sudam.domain.consult.dto.response;

/**
 * 상담 카톡 캡처에서 뽑은 상담 내용 (T-26 [상담 카톡 캡처로 채우기]). 개인정보는 뺐고, 저장하지 않는다.
 * @param text '학부모: …' 줄로 된 상담 내용. 앞뒤 공백을 지웠고 상담 메모 상한(2,000자)을 넘지 않는다
 */
public record ConsultMemoExtractionResponse(String text) {
}
