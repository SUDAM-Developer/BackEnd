package com.sudam.domain.consult.service.memo;

import com.sudam.domain.consult.dto.response.ConsultMemoExtractionResponse;
import com.sudam.domain.consult.exception.ConsultException;
import com.sudam.global.ai.AiClient;
import com.sudam.global.ai.FakeAiClient;
import com.sudam.global.ai.exception.AiException;
import com.sudam.global.ai.exception.code.AiErrorCode;
import com.sudam.global.exception.ProjectException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.mock.web.MockMultipartFile;
import tools.jackson.databind.json.JsonMapper;

import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;

@DisplayName("ConsultMemoExtractionService 캡처 검사 · 응답 해석")
class ConsultMemoExtractionServiceTest {

    private static final byte[] PNG = {(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 0x00};
    private static final byte[] JPEG = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 0x00};
    private static final String OK_RESPONSE = "{\"text\": \"  학부모: 실수가 많아요.\\n학부모: 숙제는 적게 주세요.  \"}";

    private final JsonMapper jsonMapper = JsonMapper.builder().build();

    private ConsultMemoExtractionService service(AiClient aiClient) {
        return new ConsultMemoExtractionService(aiClient, jsonMapper);
    }

    private static MockMultipartFile image(byte[] bytes) {
        // Content-Type · 확장자는 판정에 쓰지 않으므로 일부러 틀린 값을 넣는다
        return new MockMultipartFile("image", "capture.txt", "text/plain", bytes);
    }

    @Test
    @DisplayName("PNG면 image/png로 AI에 보내고, 읽은 글의 앞뒤 공백을 지워 돌려준다")
    void PNG_통과() {
        // given
        FakeAiClient aiClient = new FakeAiClient(OK_RESPONSE);

        // when
        ConsultMemoExtractionResponse response = service(aiClient).extract(image(PNG));

        // then
        assertThat(response.text()).isEqualTo("학부모: 실수가 많아요.\n학부모: 숙제는 적게 주세요.");
        assertThat(aiClient.getLastMediaType()).isEqualTo("image/png");
        assertThat(aiClient.getLastImage()).isEqualTo(PNG);
        assertThat(aiClient.getLastSystemPrompt()).contains("JSON");
    }

    @Test
    @DisplayName("AI가 놓친 전화번호 · 이메일은 ***로 가려 돌려준다")
    void 연락처_가리기() {
        // given
        FakeAiClient aiClient = new FakeAiClient(
                "{\"text\": \"학부모: 연락은 010-1234-5678로 주세요\\n학부모: 메일은 mom@example.com이요\"}");

        // when
        ConsultMemoExtractionResponse response = service(aiClient).extract(image(PNG));

        // then
        assertThat(response.text())
                .isEqualTo("학부모: 연락은 ***로 주세요\n학부모: 메일은 ***이요")
                .doesNotContain("010").doesNotContain("@");
    }

    @Test
    @DisplayName("AI가 이름 · 지울 정보를 적어 놓고 본문에 남기면 서버가 그 목록으로 지운다")
    void 목록으로_지우기() {
        // given
        FakeAiClient aiClient = new FakeAiClient("""
                {"names": {"student": ["서준"], "parent": ["박민정"], "teacher": []}, "remove": ["국민은행"],
                 "text": "학부모: 서준이 한빛고 1학년이에요\\n학부모: 국민은행 123456-01-789012 박민정이요"}
                """);

        // when
        ConsultMemoExtractionResponse response = service(aiClient).extract(image(PNG));

        // then
        assertThat(response.text()).isEqualTo("학부모: 학생이 한빛고 1학년이에요\n학부모: *** *** 학부모이요");
    }

    @Test
    @DisplayName("프롬프트는 상담 내용만 뽑고 이름 · 연락처 · 결제 정보는 빼고 학교 이름은 남기라고 지시한다")
    void 개인정보_프롬프트() {
        // given
        FakeAiClient aiClient = new FakeAiClient(OK_RESPONSE);

        // when
        service(aiClient).extract(image(PNG));

        // then
        assertThat(aiClient.getLastSystemPrompt())
                .contains("상담에 쓸 정보가 있는 말풍선만", "사람 이름을 하나도 남기지 않습니다", "전화번호", "계좌번호", "카카오톡 ID",
                        "\"선생님: \"")
                .contains("- 남기는 것: 학교 이름, 학년", "학생이 한빛중 3학년인데");
    }

    @Test
    @DisplayName("JPEG면 image/jpeg로 AI에 보낸다")
    void JPEG_통과() {
        // given
        FakeAiClient aiClient = new FakeAiClient(OK_RESPONSE);

        // when
        service(aiClient).extract(image(JPEG));

        // then
        assertThat(aiClient.getLastMediaType()).isEqualTo("image/jpeg");
    }

    @Test
    @DisplayName("Content-Type이 image/png여도 앞 바이트가 PNG · JPEG가 아니면 CONSULT400_1이고 AI를 부르지 않는다")
    void 형식_아님() {
        // given
        FakeAiClient aiClient = new FakeAiClient(OK_RESPONSE);
        MockMultipartFile gif = new MockMultipartFile("image", "capture.png", "image/png",
                "GIF89a".getBytes(StandardCharsets.US_ASCII));

        // when & then
        assertThatThrownBy(() -> service(aiClient).extract(gif))
                .isInstanceOf(ConsultException.class)
                .extracting(e -> ((ProjectException) e).getErrorCode().getCode())
                .isEqualTo("CONSULT400_1");
        assertThat(aiClient.getLastImage()).isNull();
    }

    @Test
    @DisplayName("매직 넘버보다 짧은 파일은 CONSULT400_1이다")
    void 짧은_파일() {
        assertThatThrownBy(() -> service(new FakeAiClient(OK_RESPONSE)).extract(image(new byte[]{(byte) 0x89, 0x50})))
                .isInstanceOf(ConsultException.class)
                .extracting(e -> ((ProjectException) e).getErrorCode().getCode())
                .isEqualTo("CONSULT400_1");
    }

    @Test
    @DisplayName("빈 파일이면 CONSULT400_1이다")
    void 빈_파일() {
        assertThatThrownBy(() -> service(new FakeAiClient(OK_RESPONSE)).extract(image(new byte[0])))
                .isInstanceOf(ConsultException.class)
                .extracting(e -> ((ProjectException) e).getErrorCode().getCode())
                .isEqualTo("CONSULT400_1");
    }

    @Test
    @DisplayName("파일 파트가 없으면(null) CONSULT400_1이다")
    void 파일_없음() {
        assertThatThrownBy(() -> service(new FakeAiClient(OK_RESPONSE)).extract(null))
                .isInstanceOf(ConsultException.class)
                .extracting(e -> ((ProjectException) e).getErrorCode().getCode())
                .isEqualTo("CONSULT400_1");
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = {"{\"text\": \"\"}", "{\"text\": \"  \\n \"}"})
    @DisplayName("뽑은 내용이 비었거나 공백뿐이면 CONSULT400_2이다")
    void 빈_결과(String response) {
        assertThatThrownBy(() -> service(new FakeAiClient(response)).extract(image(PNG)))
                .isInstanceOf(ConsultException.class)
                .extracting(e -> ((ProjectException) e).getErrorCode().getCode())
                .isEqualTo("CONSULT400_2");
    }

    @Test
    @DisplayName("2,000자를 넘으면 앞에서부터 2,000자까지만 돌려준다")
    void 길이_자르기() {
        // given
        String longText = "가".repeat(2100);

        // when
        ConsultMemoExtractionResponse response = service(new FakeAiClient("{\"text\": \"" + longText + "\"}"))
                .extract(image(PNG));

        // then
        assertThat(response.text()).hasSize(2000).isEqualTo("가".repeat(2000));
    }

    @Test
    @DisplayName("자르는 자리에 이모지(서로게이트 쌍)가 걸리면 반쪽을 남기지 않고 그 앞에서 자른다")
    void 길이_자르기_이모지() {
        // given  1,999자 + 이모지(UTF-16 2칸) → 2,000번째 칸이 이모지 앞쪽 반
        String text = "가".repeat(1999) + "😀" + "나나";

        // when
        ConsultMemoExtractionResponse response = service(new FakeAiClient("{\"text\": \"" + text + "\"}"))
                .extract(image(PNG));

        // then
        assertThat(response.text()).isEqualTo("가".repeat(1999));
    }

    @Test
    @DisplayName("AI 호출이 실패하면 AI503_1 예외를 그대로 던진다")
    void AI_실패_전파() {
        // given
        AiClient aiClient = mock(AiClient.class);
        given(aiClient.generateFromImage(anyString(), any(), anyString()))
                .willThrow(new AiException(AiErrorCode.AI_CALL_FAILED));

        // when & then
        assertThatThrownBy(() -> service(aiClient).extract(image(PNG)))
                .isInstanceOf(AiException.class)
                .extracting(e -> ((ProjectException) e).getErrorCode().getCode())
                .isEqualTo("AI503_1");
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = {"{\"text\": ", "그냥 글", "{\"memo\": \"내용\"}", "{\"text\": 3}"})
    @DisplayName("AI 응답이 JSON이 아니거나 text가 글이 아니면 AI503_1이다")
    void 깨진_JSON(String response) {
        assertThatThrownBy(() -> service(new FakeAiClient(response)).extract(image(PNG)))
                .isInstanceOf(AiException.class)
                .extracting(e -> ((ProjectException) e).getErrorCode().getCode())
                .isEqualTo("AI503_1");
    }

    @Test
    @ExtendWith(OutputCaptureExtension.class)
    @DisplayName("AI 응답이 JSON이 아닐 때 로그에 응답 글을 남기지 않는다")
    void 깨진_JSON_로그(CapturedOutput output) {
        // given  따옴표 없는 글은 파서가 예외 메시지에 그대로 넣는다
        FakeAiClient aiClient = new FakeAiClient("{\"text\": KimJieun01012345678}");

        // when & then
        assertThatThrownBy(() -> service(aiClient).extract(image(PNG))).isInstanceOf(AiException.class);
        assertThat(output.getAll()).contains("AI 응답이 JSON이 아님").doesNotContain("KimJieun");
    }
}
