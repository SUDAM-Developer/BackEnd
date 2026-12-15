package com.sudam.domain.home.exception.code;

import com.sudam.global.exception.code.BaseSuccessCode;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;

@Getter
@RequiredArgsConstructor
public enum HomeSuccessCode implements BaseSuccessCode {

    TODOS_FOUND(HttpStatus.OK, "HOME200_1", "홈 할 일을 조회했습니다."),
    ;

    private final HttpStatus status;
    private final String code;
    private final String message;
}
