package com.sudam.domain.user.event;

import com.sudam.domain.user.enums.Provider;
import com.sudam.global.kakao.KakaoUnlinkClient;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
@DisplayName("UserWithdrawnListener 탈퇴 커밋 뒤 카카오 연결 끊기")
class UserWithdrawnListenerTest {

    @Mock
    private KakaoUnlinkClient kakaoUnlinkClient;

    @InjectMocks
    private UserWithdrawnListener listener;

    @Test
    @DisplayName("카카오 회원이면 탈퇴 전 회원번호로 연결을 끊는다")
    void 카카오_연결_끊기() {
        // when
        listener.unlinkSocialAccount(new UserWithdrawnEvent(1L, Provider.KAKAO, "4242"));

        // then
        verify(kakaoUnlinkClient).unlink("4242");
    }
}
