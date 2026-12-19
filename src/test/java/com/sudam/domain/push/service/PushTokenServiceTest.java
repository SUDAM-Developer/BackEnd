package com.sudam.domain.push.service;

import com.sudam.domain.push.entity.PushToken;
import com.sudam.domain.push.enums.PushPlatform;
import com.sudam.domain.push.repository.PushTokenRepository;
import com.sudam.domain.user.entity.User;
import com.sudam.domain.user.exception.UserException;
import com.sudam.domain.user.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
@DisplayName("PushTokenService 푸시 토큰 저장 · 해제")
class PushTokenServiceTest {

    private static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");
    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 17, 15, 0);
    private static final LocalDateTime BEFORE = NOW.minusDays(3);
    private static final Long USER_ID = 1L;
    private static final String TOKEN = "token-a";

    @Mock
    private PushTokenRepository pushTokenRepository;

    @Mock
    private UserRepository userRepository;

    private PushTokenService service;

    @BeforeEach
    void setUp() {
        service = new PushTokenService(pushTokenRepository, userRepository,
                Clock.fixed(NOW.atZone(SEOUL).toInstant(), SEOUL));
    }

    private PushToken tokenOf(String token) {
        return PushToken.create(mock(User.class), token, BEFORE);
    }

    @Test
    @DisplayName("처음 보는 토큰을 저장하면 WEB 토큰 행을 새로 만든다")
    void 새_토큰_저장() {
        // given
        User user = mock(User.class);
        given(pushTokenRepository.findByUserIdAndToken(USER_ID, TOKEN)).willReturn(Optional.empty());
        given(userRepository.findByIdForUpdate(USER_ID)).willReturn(Optional.of(user));

        // when
        service.register(USER_ID, TOKEN);

        // then
        ArgumentCaptor<PushToken> captor = ArgumentCaptor.forClass(PushToken.class);
        verify(pushTokenRepository).save(captor.capture());
        PushToken saved = captor.getValue();
        assertThat(saved.getUser()).isSameAs(user);
        assertThat(saved.getToken()).isEqualTo(TOKEN);
        assertThat(saved.getPlatform()).isEqualTo(PushPlatform.WEB);
        assertThat(saved.getLastSeenAt()).isEqualTo(NOW);
        assertThat(saved.getRevokedAt()).isNull();
    }

    @Test
    @DisplayName("해제했던 내 토큰을 다시 저장하면 새 행 없이 다시 켜지고 등록 시각이 갱신된다")
    void 해제한_토큰_재등록() {
        // given
        PushToken existing = tokenOf(TOKEN);
        existing.revoke(BEFORE);
        given(userRepository.findByIdForUpdate(USER_ID)).willReturn(Optional.of(mock(User.class)));
        given(pushTokenRepository.findByUserIdAndToken(USER_ID, TOKEN)).willReturn(Optional.of(existing));

        // when
        service.register(USER_ID, TOKEN);

        // then
        assertThat(existing.getRevokedAt()).isNull();
        assertThat(existing.getLastSeenAt()).isEqualTo(NOW);
        verify(pushTokenRepository, never()).save(any());
    }

    @Test
    @DisplayName("같은 브라우저 토큰으로 살아 있는 다른 계정 행은 해제하고 내 행은 그대로 둔다")
    void 다른_계정_같은_토큰_해제() {
        // given
        User me = mock(User.class);
        given(me.getId()).willReturn(USER_ID);
        User other = mock(User.class);
        given(other.getId()).willReturn(2L);
        PushToken mine = PushToken.create(me, TOKEN, BEFORE);
        PushToken othersToken = PushToken.create(other, TOKEN, BEFORE);
        given(userRepository.findByIdForUpdate(USER_ID)).willReturn(Optional.of(me));
        given(pushTokenRepository.findAllByTokenAndRevokedAtIsNull(TOKEN)).willReturn(List.of(mine, othersToken));
        given(pushTokenRepository.findByUserIdAndToken(USER_ID, TOKEN)).willReturn(Optional.of(mine));

        // when
        service.register(USER_ID, TOKEN);

        // then
        assertThat(othersToken.getRevokedAt()).isEqualTo(NOW);
        assertThat(mine.getRevokedAt()).isNull();
        assertThat(mine.getLastSeenAt()).isEqualTo(NOW);
    }

    @Test
    @DisplayName("회원이 없으면 USER404_1이고 토큰을 저장하지 않는다")
    void 회원_없음() {
        // given
        given(userRepository.findByIdForUpdate(USER_ID)).willReturn(Optional.empty());

        // when & then
        assertThatThrownBy(() -> service.register(USER_ID, TOKEN))
                .isInstanceOf(UserException.class)
                .extracting(e -> ((UserException) e).getErrorCode().getCode())
                .isEqualTo("USER404_1");
        verify(pushTokenRepository, never()).save(any());
    }

    @Test
    @DisplayName("내 토큰을 해제하면 revokedAt이 채워진다")
    void 토큰_해제() {
        // given
        PushToken existing = tokenOf(TOKEN);
        given(pushTokenRepository.findByUserIdAndToken(USER_ID, TOKEN)).willReturn(Optional.of(existing));

        // when
        service.revoke(USER_ID, TOKEN);

        // then
        assertThat(existing.getRevokedAt()).isEqualTo(NOW);
    }

    @Test
    @DisplayName("없는 토큰을 해제해도 예외가 나지 않는다")
    void 없는_토큰_해제() {
        // given
        given(pushTokenRepository.findByUserIdAndToken(USER_ID, TOKEN)).willReturn(Optional.empty());

        // when & then
        assertThatCode(() -> service.revoke(USER_ID, TOKEN)).doesNotThrowAnyException();
    }

    @Test
    @DisplayName("무효 토큰 해제는 받은 토큰만 해제하고 같은 선생님의 다른 토큰은 그대로 둔다")
    void 무효_토큰_해제() {
        // given
        PushToken invalid = tokenOf(TOKEN);
        PushToken other = tokenOf("token-b");
        given(pushTokenRepository.findByUserIdAndToken(USER_ID, TOKEN)).willReturn(Optional.of(invalid));

        // when
        service.revokeInvalid(USER_ID, List.of(TOKEN));

        // then
        assertThat(invalid.getRevokedAt()).isEqualTo(NOW);
        assertThat(other.getRevokedAt()).isNull();
        verify(pushTokenRepository, never()).findByUserIdAndToken(USER_ID, "token-b");
    }
}
