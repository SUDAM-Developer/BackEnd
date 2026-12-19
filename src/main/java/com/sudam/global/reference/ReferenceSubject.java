package com.sudam.global.reference;

import com.sudam.domain.user.enums.Subject;

import java.util.List;
import java.util.Map;

/**
 * 사례 DB의 '과목' 글을 프로젝트 과목 코드로 바꾼다. '수학 (물리 병행)' · '수학 + 과학'처럼 앞에 쓴 과목을 대표 과목으로 본다.
 */
public final class ReferenceSubject {

    // 앞에서부터 처음 나오는 낱말의 과목을 고른다. '생명과학1·수학' → 과학, '영어회화' → 영어.
    private static final List<Map.Entry<String, Subject>> KEYWORDS = List.of(
            Map.entry("수학", Subject.MATH),
            Map.entry("국어", Subject.KOREAN), Map.entry("독서", Subject.KOREAN), Map.entry("논술", Subject.KOREAN),
            Map.entry("한글", Subject.KOREAN), Map.entry("문해", Subject.KOREAN),
            Map.entry("영어", Subject.ENGLISH), Map.entry("토익", Subject.ENGLISH),
            Map.entry("과학", Subject.SCIENCE), Map.entry("물리", Subject.SCIENCE), Map.entry("화학", Subject.SCIENCE),
            Map.entry("생명", Subject.SCIENCE),
            Map.entry("사회", Subject.SOCIAL), Map.entry("윤리", Subject.SOCIAL), Map.entry("한국사", Subject.SOCIAL),
            Map.entry("역사", Subject.SOCIAL), Map.entry("지리", Subject.SOCIAL), Map.entry("경제", Subject.SOCIAL));

    private ReferenceSubject() {
    }

    /***
     * 함수 기능: 과목 글에서 가장 앞에 나온 과목 낱말로 과목 코드를 정한다.
     * @param subjectText 사례 DB '과목' 칸
     * @return 과목 코드. 못 읽으면 OTHER (기타 과목은 사례를 붙이지 않는다)
     */
    public static Subject normalize(String subjectText) {
        return firstKeyword(subjectText);
    }

    private static Subject firstKeyword(String text) {
        if (text == null || text.isBlank()) {
            return Subject.OTHER;
        }
        Subject best = Subject.OTHER;
        int bestIndex = Integer.MAX_VALUE;
        for (Map.Entry<String, Subject> keyword : KEYWORDS) {
            int index = text.indexOf(keyword.getKey());
            if (index >= 0 && index < bestIndex) {
                bestIndex = index;
                best = keyword.getValue();
            }
        }
        return best;
    }
}
