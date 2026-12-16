package com.sudam.domain.curriculum.exception;

import com.sudam.global.exception.ProjectException;
import com.sudam.global.exception.code.BaseErrorCode;

public class CurriculumException extends ProjectException {

    public CurriculumException(BaseErrorCode errorCode) {
        super(errorCode);
    }
}
