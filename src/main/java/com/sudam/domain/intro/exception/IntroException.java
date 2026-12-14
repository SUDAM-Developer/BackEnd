package com.sudam.domain.intro.exception;

import com.sudam.global.exception.ProjectException;
import com.sudam.global.exception.code.BaseErrorCode;

public class IntroException extends ProjectException {

    public IntroException(BaseErrorCode errorCode) {
        super(errorCode);
    }
}
