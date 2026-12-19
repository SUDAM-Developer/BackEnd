package com.sudam.global.reference;

import java.util.EnumSet;
import java.util.List;
import java.util.Set;

/**
 * 사례를 고를 때 쓰는 학년대 (초 · 중 · 고). 사례 DB의 '대상 학년' · '학년'과 학생 학년('중2')을 같은 규칙으로 읽는다.
 */
public enum GradeBand {

    ELEMENTARY,
    MIDDLE,
    HIGH,
    ;

    // 학년대 글자로 오인되는 낱말. '초등 고학년'의 '고', '중학생 중심'의 '중심', '검정고시'의 '고'를 먼저 지운다.
    private static final List<String> NOISE = List.of("고학년", "저학년", "중심", "검정고시", "고난도", "중간");

    // 단계(유아 0 · 초 1 · 중 2 · 고 3 · 성인 4)를 찾을 낱말. 앞의 것부터 본다.
    private static final List<Marker> MARKERS = List.of(
            new Marker("유아", 0), new Marker("7세", 0),
            new Marker("초", 1),
            new Marker("중", 2),
            new Marker("고", 3), new Marker("N수", 3), new Marker("수능", 3), new Marker("재수", 3),
            new Marker("성인", 4), new Marker("대학", 4), new Marker("편입", 4));

    /***
     * 함수 기능: '중등~고3' · '초·중' · '고3·N수' · '중2' 같은 글에서 학년대를 읽는다.
     *          '~'로 이은 범위면 사이 학년대도 넣는다 ('초~고' → 초 · 중 · 고, '유아~성인' → 초 · 중 · 고).
     * @param text 학년 글 (null · 빈 글이면 빈 집합)
     * @return 읽은 학년대 (못 읽으면 빈 집합)
     */
    public static Set<GradeBand> parse(String text) {
        Set<GradeBand> bands = EnumSet.noneOf(GradeBand.class);
        if (text == null || text.isBlank()) {
            return bands;
        }
        String cleaned = text.replaceAll("\\([^)]*\\)", " ");
        for (String noise : NOISE) {
            cleaned = cleaned.replace(noise, " ");
        }

        int min = Integer.MAX_VALUE;
        int max = Integer.MIN_VALUE;
        boolean[] found = new boolean[5];
        for (Marker marker : MARKERS) {
            if (cleaned.contains(marker.word())) {
                int level = marker.level();
                found[level] = true;
                min = Math.min(min, level);
                max = Math.max(max, level);
            }
        }
        if (min == Integer.MAX_VALUE) {
            return bands;
        }
        boolean range = cleaned.contains("~");
        for (GradeBand band : values()) {
            int level = band.ordinal() + 1;
            if (found[level] || (range && min <= level && level <= max)) {
                bands.add(band);
            }
        }
        return bands;
    }

    private record Marker(String word, int level) {
    }
}
