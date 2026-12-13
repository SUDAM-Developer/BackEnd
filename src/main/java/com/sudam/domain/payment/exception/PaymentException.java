package com.sudam.domain.payment.exception;

import com.sudam.global.exception.ProjectException;
import com.sudam.global.exception.code.BaseErrorCode;

public class PaymentException extends ProjectException {

    public PaymentException(BaseErrorCode errorCode) {
        super(errorCode);
    }
}
