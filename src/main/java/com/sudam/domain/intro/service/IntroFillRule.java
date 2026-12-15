package com.sudam.domain.intro.service;

import com.sudam.domain.intro.enums.IntroFillStatus;
import com.sudam.domain.intro.enums.IntroSectionKey;

import java.util.EnumMap;
import java.util.Map;

/**
 * 칸별 진단 배지 규칙 (11.2.2). AI가 아니라 입력값으로 정한다.
 * 한 줄 소개 · 선생님 소개 · 수업 방식 · 잘 맞는 학생은 필수 입력으로 항상 채워지고,
 * 커리큘럼 · 관리 방식 · 수업 안내는 수담이 사례로 채우며, 성과는 한 줄 성과를 썼을 때만 채움이다.
 */
public final class IntroFillRule {

    private IntroFillRule() {
    }

    /***
     * 함수 기능: 8칸의 진단 배지를 정한다.
     * @param achievementLine 한 줄 성과 (선택 입력, 비었으면 null)
     * @return 칸 키 → 배지 (8칸 모두)
     */
    public static Map<IntroSectionKey, IntroFillStatus> of(String achievementLine) {
        Map<IntroSectionKey, IntroFillStatus> statuses = new EnumMap<>(IntroSectionKey.class);
        for (IntroSectionKey key : IntroSectionKey.values()) {
            statuses.put(key, statusOf(key, achievementLine));
        }
        return statuses;
    }

    private static IntroFillStatus statusOf(IntroSectionKey key, String achievementLine) {
        return switch (key) {
            case HEADLINE, ABOUT, STYLE, FIT -> IntroFillStatus.FILLED;
            case CURRICULUM, CARE, GUIDE -> IntroFillStatus.SUDAM_FILLS;
            case PROOF -> achievementLine == null || achievementLine.isBlank()
                    ? IntroFillStatus.BETTER_IF_WRITTEN
                    : IntroFillStatus.FILLED;
        };
    }
}
