package com.sudam.global.kakao;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

@DisplayName("KakaoUnlinkClient 카카오 연결 끊기")
class KakaoUnlinkClientTest {

    private static final String UNLINK_URL = "https://kapi.kakao.com/v1/user/unlink";

    @Test
    @DisplayName("어드민 키 · 회원번호로 form 요청을 보내고 성공하면 true")
    void 연결_끊기_요청() {
        // given
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        KakaoUnlinkClient client = new KakaoUnlinkClient(builder, "admin-key");
        server.expect(requestTo(UNLINK_URL))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header(HttpHeaders.AUTHORIZATION, "KakaoAK admin-key"))
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_FORM_URLENCODED))
                .andExpect(content().formDataContains(Map.of(
                        "target_id_type", "user_id", "target_id", "4242")))
                .andRespond(withSuccess("{\"id\":4242}", MediaType.APPLICATION_JSON));

        // when
        boolean unlinked = client.unlink("4242");

        // then
        assertThat(unlinked).isTrue();
        server.verify();
    }

    @Test
    @DisplayName("카카오가 실패 응답을 주면 예외 없이 false (탈퇴는 그대로)")
    void 실패는_무시() {
        // given
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        KakaoUnlinkClient client = new KakaoUnlinkClient(builder, "admin-key");
        server.expect(requestTo(UNLINK_URL)).andRespond(withServerError());

        // when
        boolean unlinked = client.unlink("4242");

        // then
        assertThat(unlinked).isFalse();
        server.verify();
    }

    @Test
    @DisplayName("어드민 키가 비어 있거나 회원번호가 없으면 카카오를 부르지 않는다")
    void 키_없음_생략() {
        // given
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        KakaoUnlinkClient noKey = new KakaoUnlinkClient(builder, "");

        // when & then
        assertThat(noKey.unlink("4242")).isFalse();
        RestClient.Builder other = RestClient.builder();
        MockRestServiceServer otherServer = MockRestServiceServer.bindTo(other).build();
        assertThat(new KakaoUnlinkClient(other, "admin-key").unlink(null)).isFalse();
        server.verify();
        otherServer.verify();
    }
}
