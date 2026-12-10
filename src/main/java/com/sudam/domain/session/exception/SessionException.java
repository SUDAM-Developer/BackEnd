package com.sudam.domain.session.exception;

import com.sudam.global.exception.ProjectException;
import com.sudam.global.exception.code.BaseErrorCode;

public class SessionException extends ProjectException {

    public SessionException(BaseErrorCode errorCode) {
        super(errorCode);
    }
}
