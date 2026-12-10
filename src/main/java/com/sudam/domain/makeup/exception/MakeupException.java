package com.sudam.domain.makeup.exception;

import com.sudam.global.exception.ProjectException;
import com.sudam.global.exception.code.BaseErrorCode;

public class MakeupException extends ProjectException {

    public MakeupException(BaseErrorCode errorCode) {
        super(errorCode);
    }
}
