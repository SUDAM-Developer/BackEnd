package com.sudam.domain.intro.service;

import com.sudam.domain.intro.enums.IntroSectionKey;
import com.sudam.global.ai.AiTextGuard;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * 소개서 AI 초안 서버 검사 (기획 'AI 프롬프트 기준' 칸별 길이 · 금지어). {@link com.sudam.global.ai.AiRetry}가
 * 어긋나면 한 번 다시 만들고, 그래도 어긋나면 {@link #repair}로 플랫폼 이름 · 이모지만 지운다.
 * 글자 수만 어긋난 초안은 선생님이 고치는 초안이라 그대로 저장한다.
 */
public final class IntroDraftCheck {

    static final int TOTAL_MIN = 900;
    static final int TOTAL_MAX = 2300;

    /** 칸별 글자 수 범위 [최소, 최대] (공백 포함). 프롬프트도 이 표를 그대로 보여 준다. */
    static final Map<IntroSectionKey, Range> LENGTH = lengths();

    private IntroDraftCheck() {
    }

    private static Map<IntroSectionKey, Range> lengths() {
        Map<IntroSectionKey, Range> map = new EnumMap<>(IntroSectionKey.class);
        map.put(IntroSectionKey.HEADLINE, new Range(30, 60));
        map.put(IntroSectionKey.ABOUT, new Range(100, 300));
        map.put(IntroSectionKey.STYLE, new Range(80, 400));
        map.put(IntroSectionKey.FIT, new Range(60, 250));
        map.put(IntroSectionKey.CURRICULUM, new Range(100, 300));
        map.put(IntroSectionKey.CARE, new Range(120, 300));
        map.put(IntroSectionKey.PROOF, new Range(80, 250));
        map.put(IntroSectionKey.GUIDE, new Range(150, 350));
        return Map.copyOf(map);
    }

    /***
     * 함수 기능: 칸별 글자 수 · 8칸 합계 · 플랫폼 이름 · 이모지를 검사한다.
     * @return 문제 목록 (비면 통과). 다시 만들 때 프롬프트에 그대로 알려 준다
     */
    public static List<String> problems(Map<IntroSectionKey, String> bodies) {
        List<String> problems = new ArrayList<>();
        int total = 0;
        for (Map.Entry<IntroSectionKey, String> entry : bodies.entrySet()) {
            IntroSectionKey key = entry.getKey();
            String body = entry.getValue();
            int length = length(body);
            total += length;
            Range range = LENGTH.get(key);
            if (range != null && (length < range.min() || length > range.max())) {
                problems.add("%s: %d자 (기준 %d~%d자)".formatted(key.name(), length, range.min(), range.max()));
            }
            problems.addAll(AiTextGuard.problems(key.name(), body));
        }
        if (total < TOTAL_MIN || total > TOTAL_MAX) {
            problems.add("8칸 합계: %d자 (기준 %d~%d자)".formatted(total, TOTAL_MIN, TOTAL_MAX));
        }
        return problems;
    }

    /***
     * 함수 기능: 서버가 고칠 수 있는 것(플랫폼 이름 · 이모지)만 지운다. 지워서 빈 칸이 되면 원문을 둔다.
     */
    public static Map<IntroSectionKey, String> repair(Map<IntroSectionKey, String> bodies) {
        Map<IntroSectionKey, String> repaired = new EnumMap<>(IntroSectionKey.class);
        bodies.forEach((key, body) -> {
            String stripped = AiTextGuard.strip(body);
            repaired.put(key, stripped == null || stripped.isEmpty() ? body : stripped);
        });
        return repaired;
    }

    static int length(String body) {
        return body == null ? 0 : body.codePointCount(0, body.length());
    }

    /** 글자 수 범위 (양 끝 포함). */
    record Range(int min, int max) {
    }
}
