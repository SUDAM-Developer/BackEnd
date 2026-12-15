package com.sudam.domain.consult.enums;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

import java.util.Arrays;

/**
 * 기간 칩 (11.3.1). DB에는 라벨과 계산용 주 수만 저장하므로(ERD period_label · period_weeks) 라벨에서 칩을 되돌린다.
 */
@Getter
@RequiredArgsConstructor
public enum PeriodChoice {

    M1("1개월", 4),
    M3("3개월", 12),
    M6("6개월", 24),
    Y1("1년", 48),
    OTHER("기타", 0),
    ;

    private final String label;
    // 칩의 주 수. 기타는 입력값을 읽어 계산한다.
    private final int weeks;

    /***
     * 함수 기능: 저장한 라벨을 칩으로 되돌린다. 칩 이름과 같지 않으면 기타다.
     */
    public static PeriodChoice fromLabel(String label) {
        return Arrays.stream(values())
                .filter(choice -> choice != OTHER && choice.label.equals(label))
                .findFirst()
                .orElse(OTHER);
    }
}
