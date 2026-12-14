package com.sudam.domain.onboarding.exception;

import com.sudam.global.exception.ProjectException;
import com.sudam.global.exception.code.BaseErrorCode;

public class OnboardingException extends ProjectException {

    public OnboardingException(BaseErrorCode errorCode) {
        super(errorCode);
    }
}
