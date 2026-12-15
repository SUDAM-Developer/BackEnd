package com.sudam.domain.consult.enums;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

// 지금 성적 칩 (11.3.1). 기타는 입력값을 라벨로 쓴다.
@Getter
@RequiredArgsConstructor
public enum CurrentLevel {

    TOP("상위권"),
    UPPER_MIDDLE("중상위권"),
    MIDDLE("중위권"),
    LOWER("하위권"),
    OTHER("기타"),
    ;

    private final String label;
}
