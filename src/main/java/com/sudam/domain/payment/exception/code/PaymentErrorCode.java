package com.sudam.domain.payment.exception.code;

import com.sudam.global.exception.code.BaseErrorCode;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;

@Getter
@RequiredArgsConstructor
public enum PaymentErrorCode implements BaseErrorCode {

    NOT_ADMIN(HttpStatus.FORBIDDEN, "PAYMENT403_1", "관리자만 사용할 수 있습니다."),
    PAYMENT_REQUEST_NOT_FOUND(HttpStatus.NOT_FOUND, "PAYMENT404_1", "결제 요청을 찾을 수 없습니다."),
    PASS_NOT_FOUND(HttpStatus.NOT_FOUND, "PAYMENT404_2", "커리큘럼 이용권을 찾을 수 없습니다."),
    ALREADY_PROCESSED(HttpStatus.CONFLICT, "PAYMENT409_1", "이미 승인 또는 반려한 결제 요청입니다."),
    INTRO_ALREADY_UNLOCKED(HttpStatus.CONFLICT, "PAYMENT409_2", "소개서 전문이 이미 열려 있습니다. 커리큘럼 이용권으로 결제해 주세요."),
    PASS_NOT_EXTENDABLE(HttpStatus.CONFLICT, "PAYMENT409_3", "연장할 수 없는 이용권입니다. 사용 전 · 만료 전에 한 번만 연장할 수 있어요."),
    PASS_NOT_USABLE(HttpStatus.CONFLICT, "PAYMENT409_4", "이미 쓰거나 만료된 이용권입니다."),
    ;

    private final HttpStatus status;
    private final String code;
    private final String message;
}
