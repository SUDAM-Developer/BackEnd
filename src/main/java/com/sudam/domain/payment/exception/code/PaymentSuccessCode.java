package com.sudam.domain.payment.exception.code;

import com.sudam.global.exception.code.BaseSuccessCode;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;

@Getter
@RequiredArgsConstructor
public enum PaymentSuccessCode implements BaseSuccessCode {

    CHECKOUT_FOUND(HttpStatus.OK, "PAYMENT200_1", "결제 안내를 조회했습니다."),
    PAYMENT_ALREADY_REQUESTED(HttpStatus.OK, "PAYMENT200_2", "이미 입금 확인을 요청한 상품입니다."),
    PAYMENT_REQUEST_FOUND(HttpStatus.OK, "PAYMENT200_3", "결제 요청을 조회했습니다."),
    PAYMENT_REQUESTS_FOUND(HttpStatus.OK, "PAYMENT200_4", "입금 내역을 조회했습니다."),
    ADMIN_PAYMENT_REQUESTS_FOUND(HttpStatus.OK, "PAYMENT200_5", "결제 요청 목록을 조회했습니다."),
    PAYMENT_APPROVED(HttpStatus.OK, "PAYMENT200_6", "결제 요청을 승인했습니다."),
    PAYMENT_REJECTED(HttpStatus.OK, "PAYMENT200_7", "결제 요청을 반려했습니다."),
    PASS_EXTENDED(HttpStatus.OK, "PAYMENT200_8", "커리큘럼 이용권을 연장했습니다."),
    PAYMENT_REQUESTED(HttpStatus.CREATED, "PAYMENT201_1", "입금 확인을 요청했습니다."),
    ;

    private final HttpStatus status;
    private final String code;
    private final String message;
}
