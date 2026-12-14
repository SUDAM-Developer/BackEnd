package com.sudam.domain.onboarding.exception.code;

import com.sudam.global.exception.code.BaseErrorCode;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;

@Getter
@RequiredArgsConstructor
public enum OnboardingErrorCode implements BaseErrorCode {

    TEACHER_PROFILE_NOT_FOUND(HttpStatus.NOT_FOUND, "ONBOARDING404_1", "선생님 프로필을 찾을 수 없습니다."),
    PREP_NOT_COMPLETED(HttpStatus.CONFLICT, "ONBOARDING409_1", "네 단계를 모두 마쳐야 카드를 닫을 수 있습니다."),
    ;

    private final HttpStatus status;
    private final String code;
    private final String message;
}
