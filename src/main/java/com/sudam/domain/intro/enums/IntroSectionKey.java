package com.sudam.domain.intro.enums;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/**
 * 소개서 8칸 (11.2.2). 짧게(SHORT)는 core 칸 5개만 보인다 (11.2.4).
 */
@Getter
@RequiredArgsConstructor
public enum IntroSectionKey {

    HEADLINE("한 줄 소개", 1, true),
    ABOUT("선생님 소개", 2, true),
    STYLE("수업 방식", 3, true),
    FIT("잘 맞는 학생", 4, false),
    CURRICULUM("커리큘럼 · 교재", 5, false),
    CARE("관리 방식", 6, true),
    PROOF("성과 · 내 경험", 7, false),
    GUIDE("수업 안내 · 상담", 8, true),
    ;

    private final String title;
    private final int sortOrder;
    private final boolean core;
}
