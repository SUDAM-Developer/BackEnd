package com.sudam.domain.auth.controller;

import com.sudam.domain.auth.dto.TokenPair;
import com.sudam.domain.auth.service.QaLoginService;
import com.sudam.global.security.util.CookieUtil;
import io.swagger.v3.oas.annotations.Hidden;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.io.IOException;

// QA용 테스트 로그인. 꺼져 있으면 빈이 없어 404다. 302 리다이렉트라 Swagger에서는 숨기고 docs/api/auth.md에 적는다.
@Hidden
@RestController
@RequestMapping("/api/v1/qa-auth")
@ConditionalOnProperty(prefix = "sudam.qa-login", name = "enabled", havingValue = "true")
public class QaAuthController {

    private final QaLoginService qaLoginService;
    private final CookieUtil cookieUtil;
    private final String successRedirectUri;

    public QaAuthController(QaLoginService qaLoginService,
                            CookieUtil cookieUtil,
                            @Value("${app.oauth2.success-redirect-uri}") String successRedirectUri) {
        this.qaLoginService = qaLoginService;
        this.cookieUtil = cookieUtil;
        this.successRedirectUri = successRedirectUri;
    }

    // 카카오 로그인 성공과 같은 형태(RT 쿠키 + #accessToken)로 리다이렉트해 프론트의 로그인 성공 처리를 그대로 쓴다.
    @GetMapping("/login")
    public void login(@RequestParam(required = false) String account,
                      @RequestParam(required = false) String key,
                      HttpServletResponse response) throws IOException {

        TokenPair tokens = qaLoginService.login(account, key);
        cookieUtil.addRefreshTokenCookie(response, tokens.refreshToken());

        response.sendRedirect(successRedirectUri + "#accessToken=" + tokens.accessToken());
    }
}
