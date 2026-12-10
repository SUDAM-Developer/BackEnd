package com.sudam.domain.session.exception.code;

import com.sudam.global.exception.code.BaseSuccessCode;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;

@Getter
@RequiredArgsConstructor
public enum SessionSuccessCode implements BaseSuccessCode {

    SESSION_CANCELED(HttpStatus.CREATED, "SESSION201_1", "휴강을 기록했습니다."),
    ;

    private final HttpStatus status;
    private final String code;
    private final String message;
}
