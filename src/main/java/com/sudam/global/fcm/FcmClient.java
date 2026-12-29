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
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;

/**
 * FCM 웹 푸시 발송 클라이언트. 키(FCM_CREDENTIALS_BASE64)가 비어 있으면 기동은 되고 발송만 건너뛴다.
 * 키를 넣었는데 형식이 틀리면 조용히 넘기지 않고 기동을 실패시킨다.
 */
@Slf4j
@Component
public class FcmClient {

    // 키가 없으면 null (발송 건너뜀)
    private final FirebaseMessaging messaging;

    // 생성자가 둘이라 스프링이 쓸 생성자를 @Autowired로 지정
    @Autowired
    public FcmClient(@Value("${sudam.fcm.credentials-base64}") String credentialsBase64) throws IOException {
        this(messagingOf(credentialsBase64));
    }

    // 테스트가 가짜 FirebaseMessaging을 넣는 생성자
    FcmClient(FirebaseMessaging messaging) {
        this.messaging = messaging;
    }

    private static FirebaseMessaging messagingOf(String credentialsBase64) throws IOException {
        if (!StringUtils.hasText(credentialsBase64)) {
            return null;
        }
        GoogleCredentials credentials = GoogleCredentials.fromStream(
                new ByteArrayInputStream(Base64.getDecoder().decode(credentialsBase64)));
        // 테스트처럼 한 JVM에서 컨텍스트가 여러 번 뜨면 기본 앱이 이미 있으므로 다시 만들지 않는다.
        FirebaseApp app = FirebaseApp.getApps().isEmpty()
                ? FirebaseApp.initializeApp(FirebaseOptions.builder().setCredentials(credentials).build())
                : FirebaseApp.getInstance();
        return FirebaseMessaging.getInstance(app);
    }

    /***
     * 함수 기능: 같은 알림을 여러 기기 토큰에 한 번에 보낸다. 외부 API 호출이라 트랜잭션 밖에서 부른다.
     *          발송 실패가 알림을 부른 쪽(결제 승인 · 학부모 답변 등)을 깨지 않도록 예외를 던지지 않고 로그만 남긴다.
     * @param tokens 보낼 FCM 등록 토큰 (최대 500개)
     * @param title  알림 제목
     * @param body   알림 본문
     * @param url    알림을 누르면 열 앱 화면 경로 (data.url, 예: /student/12). 프론트 서비스 워커가 허용 경로만 연다
     * @return 성공한 기기 수와 FCM이 UNREGISTERED로 답한 토큰. 발송하지 못했으면 성공 0 · 빈 목록
     */
    public FcmSendResult send(List<String> tokens, String title, String body, String url) {
        if (messaging == null) {
            log.warn("[FCM 키 없음] FCM_CREDENTIALS_BASE64가 비어 있어 웹 푸시를 보내지 않음");
            return FcmSendResult.notSent();
        }

        BatchResponse response;
        try {
            // addAllTokens는 9.12.0에서 deprecated지만 그대로 쓴다. 대체 API(addAllFids)는 등록 토큰이 아니라
            // Firebase Installation ID를 받아서, 프론트가 getToken()으로 보내는 등록 토큰(push_tokens.token)과 맞지 않는다.
            MulticastMessage message = MulticastMessage.builder()
                    .addAllTokens(tokens)
                    .setNotification(Notification.builder().setTitle(title).setBody(body).build())
                    .putData("url", url)
                    .build();
            response = messaging.sendEachForMulticast(message);
        } catch (FirebaseMessagingException | RuntimeException e) {
            // 메시지 검증 실패(IllegalArgumentException) 같은 런타임 예외도 부른 쪽 트랜잭션까지 올리지 않는다.
            log.error("[FCM 발송 실패] tokenCount={}", tokens.size(), e);
            return FcmSendResult.notSent();
        }

        // 응답은 보낸 토큰 순서와 같다.
        int successCount = 0;
        List<String> invalidTokens = new ArrayList<>();
        List<SendResponse> responses = response.getResponses();
        for (int i = 0; i < responses.size(); i++) {
            SendResponse sendResponse = responses.get(i);
            if (sendResponse.isSuccessful()) {
                successCount++;
                continue;
            }
            // UNREGISTERED만 '이 토큰으로는 다시 보낼 수 없다'는 뜻이라 해제한다. INVALID_ARGUMENT는 메시지가 틀려도 와서
            // 해제하면 그 선생님의 모든 기기 알림이 끊긴다. FCM 전용 코드가 없는 오류(PERMISSION_DENIED 등)면 null이다.
            MessagingErrorCode errorCode = sendResponse.getException().getMessagingErrorCode();
            if (errorCode == MessagingErrorCode.UNREGISTERED) {
                invalidTokens.add(tokens.get(i));
            } else {
                log.warn("[FCM 토큰 발송 실패] errorCode={}", errorCode);
            }
        }
        return new FcmSendResult(successCount, List.copyOf(invalidTokens));
    }
}
