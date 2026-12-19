package com.sudam.domain.makeup.exception.code;

import com.sudam.global.exception.code.BaseSuccessCode;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;

@Getter
@RequiredArgsConstructor
public enum MakeupSuccessCode implements BaseSuccessCode {

    PARENT_MAKEUP_FOUND(HttpStatus.OK, "MAKEUP200_1", "보강 요청을 조회했습니다."),
    PARENT_MAKEUP_ANSWERED(HttpStatus.OK, "MAKEUP200_2", "보강 요청에 답변했습니다."),
    MAKEUP_CANDIDATES_RESENT(HttpStatus.OK, "MAKEUP200_3", "보강 후보를 다시 보냈습니다."),
    MAKEUP_REQUESTED(HttpStatus.CREATED, "MAKEUP201_1", "보강 요청을 만들었습니다."),
    ;

    private final HttpStatus status;
    private final String code;
    private final String message;
}
