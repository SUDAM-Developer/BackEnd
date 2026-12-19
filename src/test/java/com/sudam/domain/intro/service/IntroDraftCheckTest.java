package com.sudam.domain.intro.service;

import com.sudam.domain.intro.enums.IntroSectionKey;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.EnumMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("IntroDraftCheck 소개서 초안 서버 검사")
class IntroDraftCheckTest {

    private static Map<IntroSectionKey, String> middleBodies() {
        Map<IntroSectionKey, String> bodies = new EnumMap<>(IntroSectionKey.class);
        IntroDraftCheck.LENGTH.forEach((key, range) -> bodies.put(key, "가".repeat((range.min() + range.max()) / 2)));
        return bodies;
    }

    @Test
    @DisplayName("칸별 길이 · 합계 안이고 금지어가 없으면 통과")
    void 통과() {
        // when & then
        assertThat(IntroDraftCheck.problems(middleBodies())).isEmpty();
    }

    @Test
    @DisplayName("칸 길이가 범위를 벗어나거나 합계가 900자 미만이면 문제로 남긴다")
    void 길이() {
        // given
        Map<IntroSectionKey, String> bodies = new EnumMap<>(IntroSectionKey.class);
        IntroDraftCheck.LENGTH.forEach((key, range) -> bodies.put(key, "가".repeat(range.min())));
        bodies.put(IntroSectionKey.HEADLINE, "가".repeat(61));

        // when & then
        assertThat(IntroDraftCheck.problems(bodies))
                .contains("HEADLINE: 61자 (기준 30~60자)")
                .anyMatch(problem -> problem.startsWith("8칸 합계:"));
    }

    @Test
    @DisplayName("고칠 때는 플랫폼 이름 · 이모지만 지운다")
    void 고침() {
        // given
        Map<IntroSectionKey, String> bodies = middleBodies();
        bodies.put(IntroSectionKey.PROOF, "당근에서 만난 학생 😀 성적이 올랐습니다");

        // when
        Map<IntroSectionKey, String> repaired = IntroDraftCheck.repair(bodies);

        // then
        assertThat(repaired.get(IntroSectionKey.PROOF)).isEqualTo("에서 만난 학생 성적이 올랐습니다");
        assertThat(repaired.get(IntroSectionKey.ABOUT)).isEqualTo(bodies.get(IntroSectionKey.ABOUT));
    }
}
