package com.sudam.domain.makeup.exception.code;

import com.sudam.global.exception.code.BaseSuccessCode;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;

@Getter
@RequiredArgsConstructor
public enum MakeupSuccessCode implements BaseSuccessCode {

    MAKEUP_REQUESTED(HttpStatus.CREATED, "MAKEUP201_1", "보강 요청을 만들었습니다."),
    ;

    private final HttpStatus status;
    private final String code;
    private final String message;
}
