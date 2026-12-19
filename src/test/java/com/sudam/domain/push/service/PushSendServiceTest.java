package com.sudam.domain.push.service;

import com.sudam.domain.push.entity.PushToken;
import com.sudam.domain.push.repository.PushTokenRepository;
import com.sudam.domain.user.entity.User;
import com.sudam.global.fcm.FcmClient;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
@DisplayName("PushSendService 웹 푸시 발송")
class PushSendServiceTest {

    private static final Long USER_ID = 1L;
    private static final String TITLE = "수담";
    private static final String BODY = "민준 학생 수업이 끝났어요";
    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 17, 15, 0);

    @Mock
    private PushTokenRepository pushTokenRepository;

    @Mock
    private PushTokenService pushTokenService;

    @Mock
    private FcmClient fcmClient;

    @InjectMocks
    private PushSendService service;

    private PushToken tokenOf(String token) {
        return PushToken.create(mock(User.class), token, NOW);
    }

    @Test
    @DisplayName("해제되지 않은 토큰이 없으면 FCM을 부르지 않는다")
    void 토큰_없음() {
        // given
        given(pushTokenRepository.findAllByUserIdAndRevokedAtIsNull(USER_ID)).willReturn(List.of());

        // when
        service.send(USER_ID, TITLE, BODY);

        // then
        verify(fcmClient, never()).send(anyList(), any(), any());
    }

    @Test
    @DisplayName("FCM이 무효라고 답한 토큰만 해제한다")
    void 무효_토큰_해제() {
        // given
        given(pushTokenRepository.findAllByUserIdAndRevokedAtIsNull(USER_ID))
                .willReturn(List.of(tokenOf("token-a"), tokenOf("token-b")));
        given(fcmClient.send(List.of("token-a", "token-b"), TITLE, BODY)).willReturn(List.of("token-b"));

        // when
        service.send(USER_ID, TITLE, BODY);

        // then
        verify(pushTokenService).revokeInvalid(USER_ID, List.of("token-b"));
    }

    @Test
    @DisplayName("무효 토큰이 없으면 해제를 부르지 않는다")
    void 무효_토큰_없음() {
        // given
        given(pushTokenRepository.findAllByUserIdAndRevokedAtIsNull(USER_ID)).willReturn(List.of(tokenOf("token-a")));
        given(fcmClient.send(List.of("token-a"), TITLE, BODY)).willReturn(List.of());

        // when
        service.send(USER_ID, TITLE, BODY);

        // then
        verify(pushTokenService, never()).revokeInvalid(anyLong(), anyList());
    }
}
