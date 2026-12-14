package com.sudam.domain.session.exception.code;

import com.sudam.global.exception.code.BaseSuccessCode;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;

@Getter
@RequiredArgsConstructor
public enum SessionSuccessCode implements BaseSuccessCode {

    TIME_CHANGE_OPTIONS_FOUND(HttpStatus.OK, "SESSION200_1", "바꿀 수 있는 시간을 조회했습니다."),
    TIME_CHANGE_APPLIED(HttpStatus.OK, "SESSION200_2", "수업 시간을 바꿨습니다."),
    SESSION_CANCELED(HttpStatus.CREATED, "SESSION201_1", "휴강을 기록했습니다."),
    TIME_CHANGE_REQUESTED(HttpStatus.CREATED, "SESSION201_2", "수업 시간 바꾸기를 요청했습니다."),
    ;

    private final HttpStatus status;
    private final String code;
    private final String message;
}
