package com.sudam.domain.push.exception.code;

import com.sudam.global.exception.code.BaseSuccessCode;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;

@Getter
@RequiredArgsConstructor
public enum PushSuccessCode implements BaseSuccessCode {

    TOKEN_REGISTERED(HttpStatus.OK, "PUSH200_1", "푸시 토큰을 저장했습니다."),
    TOKEN_REVOKED(HttpStatus.OK, "PUSH200_2", "푸시 토큰을 해제했습니다."),
    ;

    private final HttpStatus status;
    private final String code;
    private final String message;
}
