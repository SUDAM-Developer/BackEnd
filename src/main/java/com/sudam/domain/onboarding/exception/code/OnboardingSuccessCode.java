package com.sudam.domain.onboarding.exception.code;

import com.sudam.global.exception.code.BaseSuccessCode;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;

@Getter
@RequiredArgsConstructor
public enum OnboardingSuccessCode implements BaseSuccessCode {

    ONBOARDING_FOUND(HttpStatus.OK, "ONBOARDING200_1", "첫 과외 준비 상태가 성공적으로 조회되었습니다."),
    PREP_CARD_HIDDEN(HttpStatus.OK, "ONBOARDING200_2", "첫 과외 준비 카드를 닫았습니다."),
    ;

    private final HttpStatus status;
    private final String code;
    private final String message;
}
