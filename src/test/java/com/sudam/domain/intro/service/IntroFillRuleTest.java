package com.sudam.domain.intro.service;

import com.sudam.domain.intro.enums.IntroFillStatus;
import com.sudam.domain.intro.enums.IntroSectionKey;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("IntroFillRule 칸 진단 배지")
class IntroFillRuleTest {

    @Test
    @DisplayName("필수 입력 4칸은 채움, 커리큘럼 · 관리 · 안내는 수담이 채워요, 성과는 한 줄 성과가 없으면 쓰면 더 좋아요")
    void 성과_없음() {
        // when
        Map<IntroSectionKey, IntroFillStatus> statuses = IntroFillRule.of(null);

        // then
        assertThat(statuses).hasSize(8)
                .containsEntry(IntroSectionKey.HEADLINE, IntroFillStatus.FILLED)
                .containsEntry(IntroSectionKey.ABOUT, IntroFillStatus.FILLED)
                .containsEntry(IntroSectionKey.STYLE, IntroFillStatus.FILLED)
                .containsEntry(IntroSectionKey.FIT, IntroFillStatus.FILLED)
                .containsEntry(IntroSectionKey.CURRICULUM, IntroFillStatus.SUDAM_FILLS)
                .containsEntry(IntroSectionKey.CARE, IntroFillStatus.SUDAM_FILLS)
                .containsEntry(IntroSectionKey.GUIDE, IntroFillStatus.SUDAM_FILLS)
                .containsEntry(IntroSectionKey.PROOF, IntroFillStatus.BETTER_IF_WRITTEN);
    }

    @Test
    @DisplayName("한 줄 성과를 쓰면 성과 칸은 채움이다")
    void 성과_있음() {
        // when & then
        assertThat(IntroFillRule.of("모의고사 3등급 → 1등급")).containsEntry(IntroSectionKey.PROOF, IntroFillStatus.FILLED);
    }
}
