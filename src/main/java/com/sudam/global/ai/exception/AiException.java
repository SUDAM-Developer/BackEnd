package com.sudam.global.ai.exception;

import com.sudam.global.exception.ProjectException;
import com.sudam.global.exception.code.BaseErrorCode;

public class AiException extends ProjectException {

    public AiException(BaseErrorCode errorCode) {
        super(errorCode);
    }
}
