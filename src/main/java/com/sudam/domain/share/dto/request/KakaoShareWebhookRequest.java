package com.sudam.domain.share.dto.request;

import com.fasterxml.jackson.annotation.JsonProperty;

public record KakaoShareWebhookRequest(

        @JsonProperty("CHAT_TYPE")
        String chatType, // 메시지가 간 채팅방 종류 ex) MemoChat(나와의 채팅), DirectChat(1:1), MultiChat(그룹)

        @JsonProperty("HASH_CHAT_ID")
        String hashChatId, // 채팅방 참고용 해시 ID (같은 채팅방이라도 서비스마다 다름)

        Long shareId // 프론트가 serverCallbackArgs에 넣은 공유 기록 ID. 카카오가 그대로 돌려준다
) {}
