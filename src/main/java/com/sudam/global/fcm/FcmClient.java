package com.sudam.global.fcm;

import com.google.auth.oauth2.GoogleCredentials;
import com.google.firebase.FirebaseApp;
import com.google.firebase.FirebaseOptions;
import com.google.firebase.messaging.BatchResponse;
import com.google.firebase.messaging.FirebaseMessaging;
import com.google.firebase.messaging.FirebaseMessagingException;
import com.google.firebase.messaging.MessagingErrorCode;
import com.google.firebase.messaging.MulticastMessage;
import com.google.firebase.messaging.Notification;
import com.google.firebase.messaging.SendResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Set;

/**
 * FCM 웹 푸시 발송 클라이언트. 키(FCM_CREDENTIALS_BASE64)가 비어 있으면 기동은 되고 발송만 건너뛴다.
 * 키를 넣었는데 형식이 틀리면 조용히 넘기지 않고 기동을 실패시킨다.
 */
@Slf4j
@Component
public class FcmClient {

    // FCM이 '이 토큰으로는 다시 보낼 수 없다'고 답하는 코드. 받은 토큰은 해제한다.
    private static final Set<MessagingErrorCode> INVALID_TOKEN_CODES =
            Set.of(MessagingErrorCode.UNREGISTERED, MessagingErrorCode.INVALID_ARGUMENT);

    // 키가 없으면 null (발송 건너뜀)
    private final FirebaseMessaging messaging;

    public FcmClient(@Value("${sudam.fcm.credentials-base64}") String credentialsBase64) throws IOException {
        if (!StringUtils.hasText(credentialsBase64)) {
            this.messaging = null;
            return;
        }
        GoogleCredentials credentials = GoogleCredentials.fromStream(
                new ByteArrayInputStream(Base64.getDecoder().decode(credentialsBase64)));
        // 테스트처럼 한 JVM에서 컨텍스트가 여러 번 뜨면 기본 앱이 이미 있으므로 다시 만들지 않는다.
        FirebaseApp app = FirebaseApp.getApps().isEmpty()
                ? FirebaseApp.initializeApp(FirebaseOptions.builder().setCredentials(credentials).build())
                : FirebaseApp.getInstance();
        this.messaging = FirebaseMessaging.getInstance(app);
    }

    /***
     * 함수 기능: 같은 알림을 여러 기기 토큰에 한 번에 보낸다. 외부 API 호출이라 트랜잭션 밖에서 부른다.
     *          발송 실패가 알림을 부른 쪽(결제 승인 · 학부모 답변 등)을 깨지 않도록 예외를 던지지 않고 로그만 남긴다.
     * @param tokens 보낼 FCM 등록 토큰 (최대 500개)
     * @param title  알림 제목
     * @param body   알림 본문
     * @return FCM이 무효라고 답한 토큰 (UNREGISTERED · INVALID_ARGUMENT). 없거나 발송하지 못했으면 빈 목록
     */
    public List<String> send(List<String> tokens, String title, String body) {
        if (messaging == null) {
            log.warn("[FCM 키 없음] FCM_CREDENTIALS_BASE64가 비어 있어 웹 푸시를 보내지 않음");
            return List.of();
        }

        // addAllTokens는 9.12.0에서 deprecated지만 그대로 쓴다. 대체 API(addAllFids)는 등록 토큰이 아니라
        // Firebase Installation ID를 받아서, 프론트가 getToken()으로 보내는 등록 토큰(push_tokens.token)과 맞지 않는다.
        MulticastMessage message = MulticastMessage.builder()
                .addAllTokens(tokens)
                .setNotification(Notification.builder().setTitle(title).setBody(body).build())
                .build();

        BatchResponse response;
        try {
            response = messaging.sendEachForMulticast(message);
        } catch (FirebaseMessagingException e) {
            log.error("[FCM 발송 실패] tokenCount={}", tokens.size(), e);
            return List.of();
        }

        // 응답은 보낸 토큰 순서와 같다.
        List<String> invalidTokens = new ArrayList<>();
        List<SendResponse> responses = response.getResponses();
        for (int i = 0; i < responses.size(); i++) {
            SendResponse sendResponse = responses.get(i);
            if (sendResponse.isSuccessful()) {
                continue;
            }
            MessagingErrorCode errorCode = sendResponse.getException().getMessagingErrorCode();
            if (INVALID_TOKEN_CODES.contains(errorCode)) {
                invalidTokens.add(tokens.get(i));
            } else {
                log.warn("[FCM 토큰 발송 실패] errorCode={}", errorCode);
            }
        }
        return List.copyOf(invalidTokens);
    }
}
