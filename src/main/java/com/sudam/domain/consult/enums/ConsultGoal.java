package com.sudam.domain.consult.enums;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

// 목표 칩 (11.3.1). 기타는 입력값을 라벨로 쓴다.
@Getter
@RequiredArgsConstructor
public enum ConsultGoal {

    SCHOOL_EXAM("내신 대비"),
    SUNEUNG("수능 대비"),
    ADVANCE("선행"),
    BASICS("기초 다지기"),
    OTHER("기타"),
    ;

    private final String label;
}
