package com.sudam.domain.consult.exception;

import com.sudam.global.exception.ProjectException;
import com.sudam.global.exception.code.BaseErrorCode;

public class ConsultException extends ProjectException {

    public ConsultException(BaseErrorCode errorCode) {
        super(errorCode);
    }
}
