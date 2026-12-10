package com.sudam.domain.session.exception.code;

import com.sudam.global.exception.code.BaseErrorCode;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;

@Getter
@RequiredArgsConstructor
public enum SessionErrorCode implements BaseErrorCode {

    SESSION_NOT_FOUND(HttpStatus.NOT_FOUND, "SESSION404_1", "수업 회차를 찾을 수 없습니다."),
    ALREADY_RECORDED(HttpStatus.CONFLICT, "SESSION409_1", "이미 기록한 수업은 휴강할 수 없습니다."),
    ALREADY_CANCELED(HttpStatus.CONFLICT, "SESSION409_2", "이미 휴강한 수업입니다."),
    ALREADY_SETTLED(HttpStatus.CONFLICT, "SESSION409_3", "이미 정산된 날짜의 수업은 휴강할 수 없습니다."),
    ;

    private final HttpStatus status;
    private final String code;
    private final String message;
}
