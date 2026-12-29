package com.sudam.global.fcm;

import com.google.firebase.messaging.BatchResponse;
import com.google.firebase.messaging.FirebaseMessaging;
import com.google.firebase.messaging.FirebaseMessagingException;
import com.google.firebase.messaging.MessagingErrorCode;
import com.google.firebase.messaging.MulticastMessage;
import com.google.firebase.messaging.SendResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;

@ExtendWith(MockitoExtension.class)
@DisplayName("FcmClient 웹 푸시 발송")
class FcmClientTest {

    private static final List<String> TOKENS = List.of("token-a", "token-b", "token-c", "token-d");

    @Mock
    private FirebaseMessaging messaging;

    private FcmClient client;

    @BeforeEach
    void setUp() {
        client = new FcmClient(messaging);
    }

    private static SendResponse success() {
        SendResponse response = mock(SendResponse.class);
        given(response.isSuccessful()).willReturn(true);
        return response;
    }

    private static SendResponse failure(MessagingErrorCode errorCode) {
        FirebaseMessagingException exception = mock(FirebaseMessagingException.class);
        given(exception.getMessagingErrorCode()).willReturn(errorCode);
        SendResponse response = mock(SendResponse.class);
        given(response.isSuccessful()).willReturn(false);
        given(response.getException()).willReturn(exception);
        return response;
    }

    @Test
    @DisplayName("성공 수를 세고 UNREGISTERED 토큰만 무효로 돌려주며, INVALID_ARGUMENT · FCM 전용 코드가 없는 실패(null)는 해제하지 않는다")
    void UNREGISTERED만_무효() throws Exception {
        // given
        // 응답 mock은 다른 stub 안에서 만들면 Mockito가 막으므로 먼저 만든다.
        List<SendResponse> responses = List.of(success(), failure(MessagingErrorCode.UNREGISTERED),
                failure(MessagingErrorCode.INVALID_ARGUMENT), failure(null));
        BatchResponse batch = mock(BatchResponse.class);
        given(batch.getResponses()).willReturn(responses);
        given(messaging.sendEachForMulticast(any(MulticastMessage.class))).willReturn(batch);

        // when
        FcmSendResult result = client.send(TOKENS, "제목", "본문", "/home");

        // then
        assertThat(result.successCount()).isEqualTo(1);
        assertThat(result.isDelivered()).isTrue();
        assertThat(result.invalidTokens()).containsExactly("token-b");
    }

    @Test
    @DisplayName("발송 중 런타임 예외가 나도 던지지 않고 보내지 못함(성공 0)을 돌려준다")
    void 런타임_예외() throws Exception {
        // given
        given(messaging.sendEachForMulticast(any(MulticastMessage.class)))
                .willThrow(new IllegalStateException("boom"));

        // when & then
        assertThat(client.send(TOKENS, "제목", "본문", "/home")).isEqualTo(FcmSendResult.notSent());
    }

    @Test
    @DisplayName("FCM 호출이 실패해도 던지지 않고 보내지 못함(성공 0)을 돌려준다")
    void FCM_호출_실패() throws Exception {
        // given
        given(messaging.sendEachForMulticast(any(MulticastMessage.class)))
                .willThrow(mock(FirebaseMessagingException.class));

        // when & then
        assertThat(client.send(TOKENS, "제목", "본문", "/home")).isEqualTo(FcmSendResult.notSent());
    }

    @Test
    @DisplayName("키가 없으면 FCM을 부르지 않고 보내지 못함(성공 0)을 돌려준다")
    void 키_없음() {
        // when & then
        assertThat(new FcmClient((FirebaseMessaging) null).send(TOKENS, "제목", "본문", "/home")).isEqualTo(FcmSendResult.notSent());
    }
}
