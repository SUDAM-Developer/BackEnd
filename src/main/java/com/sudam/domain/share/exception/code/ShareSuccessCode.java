package com.sudam.domain.share.exception.code;

import com.sudam.global.exception.code.BaseSuccessCode;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;

@Getter
@RequiredArgsConstructor
public enum ShareSuccessCode implements BaseSuccessCode {

    SHARE_SENT(HttpStatus.OK, "SHARE200_1", "공유를 보낸 것으로 기록했습니다."),
    WEBHOOK_RECEIVED(HttpStatus.OK, "SHARE200_2", "카카오톡 공유 웹훅을 받았습니다."),
    SHARE_HISTORY_FOUND(HttpStatus.OK, "SHARE200_3", "발송 기록을 조회했습니다."),
    SHARE_CREATED(HttpStatus.CREATED, "SHARE201_1", "공유 정보가 생성되었습니다."),
    ;

    private final HttpStatus status;
    private final String code;
    private final String message;
}
