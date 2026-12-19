package com.sudam.global.reference;

import com.sudam.domain.user.enums.Subject;

import java.util.Set;

/**
 * 인기 선생님 사례 한 건 (소개서 · 커리큘럼 공통). {@link ReferenceSelector}가 과목 · 학년대로 고를 때 쓴다.
 */
public interface Reference {

    /** 사례 DB 순서 (0부터). 고르는 순서를 늘 같게 하려고 쓴다. */
    int order();

    Subject subject();

    Set<GradeBand> bands();

    /** 프롬프트에 넣을 만큼 내용이 있는지. '정보 부족' 사례는 뒤로 미룬다. */
    boolean isInformative();
}
