package com.sudam.domain.consult.service.memo;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("ConsultMemoMasker 남은 개인정보 지우기")
class ConsultMemoMaskerTest {

    private static final Map<String, List<String>> NO_NAMES = Map.of();

    @Test
    @DisplayName("이름은 역할 이름으로, 지울 정보는 ***로 바꾸고 학교 이름 · 성적은 그대로 둔다")
    void 이름과_지울_정보() {
        // given
        String text = "학부모: 서준이 한빛고 1학년이고 수학 3등급이에요\n학부모: 국민은행 박민정으로 입금할게요\n선생님: 서준 학생 토요일 2시 어때요?";

        // when
        String masked = ConsultMemoMasker.mask(text,
                Map.of("학생", List.of("박서준", "서준"), "학부모", List.of("박민정")), List.of("국민은행"));

        // then
        assertThat(masked).isEqualTo(
                "학부모: 학생이 한빛고 1학년이고 수학 3등급이에요\n학부모: *** 학부모으로 입금할게요\n선생님: 학생 학생 토요일 2시 어때요?");
    }

    @Test
    @DisplayName("성이 붙은 이름만 적혀 있어도 성을 뗀 이름까지 바꾼다")
    void 성을_뗀_이름() {
        assertThat(ConsultMemoMasker.mask("선생님: 하윤아 시험은 언제야?", Map.of("학생", List.of("이하윤")), List.of()))
                .isEqualTo("선생님: 학생아 시험은 언제야?");
    }

    @Test
    @DisplayName("학부모로 잘못 적은 '박서준'보다 학생으로 적은 '서준'을 먼저 쓴다")
    void 적힌_이름_우선() {
        assertThat(ConsultMemoMasker.mask("서준이 3등급이에요",
                Map.of("학생", List.of("서준"), "학부모", List.of("박서준")), List.of()))
                .isEqualTo("학생이 3등급이에요");
    }

    @Test
    @DisplayName("이름 자리에 호칭이나 조사가 붙은 이름이 와도 화자 표기 · '학원이' 같은 말은 바꾸지 않는다")
    void 다른_말_보존() {
        // given
        String text = "선생님: 학원이 멀어요?\n학부모: 엄마가 데려다줘요";

        // when & then
        assertThat(ConsultMemoMasker.mask(text,
                Map.of("학생", List.of("채원이", "원"), "학부모", List.of("엄마"), "선생님", List.of("선생님")), List.of()))
                .isEqualTo(text);
    }

    @Test
    @DisplayName("지울 정보에 짧은 숫자나 한 글자가 와도 성적 · 시간은 지우지 않는다")
    void 짧은_값_보존() {
        assertThat(ConsultMemoMasker.mask("과학은 90점, 6시 수업", NO_NAMES, List.of("90", "6", " ")))
                .isEqualTo("과학은 90점, 6시 수업");
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = {"123456-01-789012", "110-123-456789", "3333-04-1234567", "1002333444555", "010-1234-5678"})
    @DisplayName("AI가 목록에 적지 않은 계좌번호 · 전화번호 모양도 가린다")
    void 번호_모양(String number) {
        assertThat(ConsultMemoMasker.mask("학부모: " + number + "로 보낼게요", NO_NAMES, List.of()))
                .isEqualTo("학부모: ***로 보낼게요");
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = {"2026-12-22 기말고사", "국영수 90 85 70 88 92점", "12월 15일~12월 19일 6시 30분"})
    @DisplayName("날짜 · 점수 나열은 계좌번호로 보지 않는다")
    void 날짜_점수_보존(String text) {
        assertThat(ConsultMemoMasker.mask(text, NO_NAMES, List.of())).isEqualTo(text);
    }
}
