package com.sudam.domain.consult.enums;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

import java.util.Arrays;

/**
 * 수업 횟수 칩 (11.3.1). DB에는 라벨과 주 n회만 저장하므로(ERD frequency_label · lessons_per_week) 라벨에서 칩을 되돌린다.
 */
@Getter
@RequiredArgsConstructor
public enum FrequencyChoice {

    W1("주 1회", 1),
    W2("주 2회", 2),
    W3("주 3회", 3),
    OTHER("기타", 0),
    ;

    private final String label;
    // 칩의 주 n회. 기타는 입력값을 읽어 계산한다.
    private final int lessonsPerWeek;

    /***
     * 함수 기능: 저장한 라벨을 칩으로 되돌린다. 칩 이름과 같지 않으면 기타다.
     */
    public static FrequencyChoice fromLabel(String label) {
        return Arrays.stream(values())
                .filter(choice -> choice != OTHER && choice.label.equals(label))
                .findFirst()
                .orElse(OTHER);
    }
}
