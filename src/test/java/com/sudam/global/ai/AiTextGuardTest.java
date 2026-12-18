package com.sudam.global.ai;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("AiTextGuard 플랫폼 이름 · 이모지 검사")
class AiTextGuardTest {

    @Test
    @DisplayName("플랫폼 이름과 이모지를 찾고, 화살표 · 원문자 · 가운뎃점은 문제로 보지 않는다")
    void 찾기() {
        // when & then
        assertThat(AiTextGuard.problems("PROOF", "숨고에서 만난 학생 😀")).containsExactly(
                "PROOF: 플랫폼 이름 '숨고'", "PROOF: 이모지");
        assertThat(AiTextGuard.problems("STYLE", "개념 → 문제 ① 정리 · 오답")).isEmpty();
    }

    @Test
    @DisplayName("지우면 겹친 공백도 정리한다")
    void 지우기() {
        // when & then
        assertThat(AiTextGuard.strip("김과외 수업 ✨ 안내")).isEqualTo("수업 안내");
    }
}
