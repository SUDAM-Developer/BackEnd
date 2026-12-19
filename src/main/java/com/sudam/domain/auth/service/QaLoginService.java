package com.sudam.domain.auth.service;

import com.sudam.domain.auth.dto.TokenPair;
import com.sudam.domain.auth.exception.AuthException;
import com.sudam.domain.auth.exception.code.AuthErrorCode;
import com.sudam.domain.user.entity.User;
import com.sudam.domain.user.enums.Provider;
import com.sudam.domain.user.service.UserService;
import com.sudam.global.security.token.TokenStore;
import com.sudam.global.security.util.JwtUtil;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.regex.Pattern;

// QA용 테스트 로그인. sudam.qa-login.enabled = true일 때만 빈이 생긴다. 운영 서버에서는 켜지 않는다.
@Slf4j
@Service
@ConditionalOnProperty(prefix = "sudam.qa-login", name = "enabled", havingValue = "true")
public class QaLoginService {

    // 실제 카카오 회원번호는 숫자라 이 접두사와 겹치지 않는다. 이 형식 밖의 계정으로는 로그인시키지 않는다.
    private static final Pattern QA_ACCOUNT = Pattern.compile("^qa-[a-z0-9-]{1,40}$");
    private static final String QA_EMAIL_DOMAIN = "@sudam.test";
    private static final int MIN_KEY_LENGTH = 16;

    private final UserService userService;
    private final QaAccountPreparer qaAccountPreparer;
    private final JwtUtil jwtUtil;
    private final TokenStore tokenStore;
    private final byte[] key;

    public QaLoginService(UserService userService, QaAccountPreparer qaAccountPreparer,
                          JwtUtil jwtUtil, TokenStore tokenStore,
                          @Value("${sudam.qa-login.key:}") String key) {
        // 켜 놓고 키를 비우면 누구나 들어올 수 있으므로 기동을 막는다.
        if (key == null || key.trim().length() < MIN_KEY_LENGTH) {
            throw new IllegalStateException(
                    "sudam.qa-login.enabled가 true면 SUDAM_QA_LOGIN_KEY를 " + MIN_KEY_LENGTH + "자 이상으로 넣어야 합니다.");
        }
        this.userService = userService;
        this.qaAccountPreparer = qaAccountPreparer;
        this.jwtUtil = jwtUtil;
        this.tokenStore = tokenStore;
        this.key = key.trim().getBytes(StandardCharsets.UTF_8);
    }

    // QA 계정 토큰을 카카오 로그인 성공과 같은 방식으로 발급한다. 계정이 없으면 가입시키고, 이름에 맞는 시작 상태(QaAccountPreset)로 채운다.
    public TokenPair login(String account, String key) {
        // 비교 시간이 일정해서 키를 한 글자씩 맞혀 볼 수 없다.
        if (key == null || !MessageDigest.isEqual(this.key, key.getBytes(StandardCharsets.UTF_8))) {
            throw new AuthException(AuthErrorCode.QA_LOGIN_KEY_MISMATCH);
        }
        if (account == null || !QA_ACCOUNT.matcher(account).matches()) {
            throw new AuthException(AuthErrorCode.INVALID_QA_ACCOUNT);
        }

        User user = userService.findOrCreate(Provider.KAKAO, account, account + QA_EMAIL_DOMAIN);
        qaAccountPreparer.prepare(user.getId(), account);

        String refreshToken = jwtUtil.createRefreshToken(user.getId(), user.getRole());
        tokenStore.saveRefreshToken(user.getId(), refreshToken);

        log.info("[QA 로그인] account={}, userId={}", account, user.getId());
        return new TokenPair(jwtUtil.createAccessToken(user.getId(), user.getRole()), refreshToken);
    }
}
