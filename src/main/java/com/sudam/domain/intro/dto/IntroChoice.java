package com.sudam.domain.intro.dto;

/**
 * 칩 하나의 선택값. 코드가 OTHER일 때만 other(직접 입력, 1~20자)가 있다.
 */
public record IntroChoice<E extends Enum<E>>(E code, String other) {
}
