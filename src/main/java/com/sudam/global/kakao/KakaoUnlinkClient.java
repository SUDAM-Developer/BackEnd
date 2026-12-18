package com.sudam.global.kakao;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClient;

import java.time.Duration;

/**
 * 카카오 연결 끊기(unlink). 회원 탈퇴 뒤 앱과 카카오 계정의 연결을 끊는다.
 * 사용자 액세스 토큰을 보관하지 않으므로 어드민 키 방식(KakaoAK + 회원번호)으로 부른다.
 * 실패해도 탈퇴는 이미 끝났으므로 예외를 던지지 않고 로그만 남긴다.
 */
@Slf4j
@Component
public class KakaoUnlinkClient {

    private static final String BASE_URL = "https://kapi.kakao.com";
    private static final String UNLINK_PATH = "/v1/user/unlink";
    private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(3);
    private static final Duration READ_TIMEOUT = Duration.ofSeconds(5);

    private final RestClient restClient;
    private final boolean hasAdminKey;

    @Autowired
    public KakaoUnlinkClient(@Value("${sudam.kakao.admin-key}") String adminKey) {
        this(RestClient.builder().requestFactory(createRequestFactory()), adminKey);
    }

    // 테스트에서 MockRestServiceServer를 붙인 빌더를 넘기려고 연 package-private 생성자.
    KakaoUnlinkClient(RestClient.Builder builder, String adminKey) {
        this.restClient = builder
                .baseUrl(BASE_URL)
                .defaultHeader(HttpHeaders.AUTHORIZATION, "KakaoAK " + adminKey)
                .build();
        this.hasAdminKey = StringUtils.hasText(adminKey);
    }

    private static SimpleClientHttpRequestFactory createRequestFactory() {
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(CONNECT_TIMEOUT);
        requestFactory.setReadTimeout(READ_TIMEOUT);
        return requestFactory;
    }

    /***
     * 함수 기능: 카카오 회원번호로 앱 연결을 끊는다. 키가 없으면 부르지 않고, 실패하면 warn 로그만 남긴다.
     * @param kakaoUserId 카카오 회원번호 (users.provider_id)
     * @return 카카오가 연결 끊기를 받아들였으면 true
     */
    public boolean unlink(String kakaoUserId) {
        if (!hasAdminKey) {
            log.warn("[카카오 연결 끊기 생략] KAKAO_ADMIN_KEY가 비어 있음");
            return false;
        }
        if (!StringUtils.hasText(kakaoUserId)) {
            log.warn("[카카오 연결 끊기 생략] 카카오 회원번호가 없음");
            return false;
        }

        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("target_id_type", "user_id");
        form.add("target_id", kakaoUserId);
        try {
            restClient.post()
                    .uri(UNLINK_PATH)
                    .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                    .body(form)
                    .retrieve()
                    .toBodilessEntity();
            return true;
        } catch (RuntimeException e) {
            // 커밋 뒤에 불리므로 어떤 예외도 탈퇴 응답을 깨뜨리지 않게 모두 삼킨다 (RestClientException 포함).
            // 회원번호는 개인 식별값이라 로그에 남기지 않는다.
            log.warn("[카카오 연결 끊기 실패] message={}", e.getMessage());
            return false;
        }
    }
}
