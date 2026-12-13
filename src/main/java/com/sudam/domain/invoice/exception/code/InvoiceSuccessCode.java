package com.sudam.domain.invoice.exception.code;

import com.sudam.global.exception.code.BaseSuccessCode;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;

@Getter
@RequiredArgsConstructor
public enum InvoiceSuccessCode implements BaseSuccessCode {

    INVOICES_FOUND(HttpStatus.OK, "INVOICE200_1", "입금 현황이 성공적으로 조회되었습니다."),
    REPORT_INVOICE_FOUND(HttpStatus.OK, "INVOICE200_2", "교육비 안내가 성공적으로 조회되었습니다."),
    AMOUNT_ADJUSTED(HttpStatus.OK, "INVOICE200_3", "교육비가 성공적으로 수정되었습니다."),
    RENOTIFIED(HttpStatus.OK, "INVOICE200_4", "입금 안내를 다시 보냈습니다."),
    PARENT_INVOICE_FOUND(HttpStatus.OK, "INVOICE200_5", "교육비 안내를 열었습니다."),
    PARENT_CONFIRM_REQUESTED(HttpStatus.OK, "INVOICE200_6", "입금 확인을 요청했습니다."),
    PAYMENT_CONFIRMED(HttpStatus.CREATED, "INVOICE201_1", "입금이 성공적으로 확인되었습니다."),
    ;

    private final HttpStatus status;
    private final String code;
    private final String message;
}
