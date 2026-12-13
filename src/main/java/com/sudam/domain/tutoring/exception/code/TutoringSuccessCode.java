package com.sudam.domain.tutoring.exception.code;

import com.sudam.global.exception.code.BaseSuccessCode;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;

@Getter
@RequiredArgsConstructor
public enum TutoringSuccessCode implements BaseSuccessCode {

    LAST_ACCOUNT_FOUND(HttpStatus.OK, "TUTORING200_1", "지난 과외 계좌를 조회했습니다."),
    LIST_FOUND(HttpStatus.OK, "TUTORING200_2", "학생 목록을 조회했습니다."),
    BANKS_FOUND(HttpStatus.OK, "TUTORING200_3", "은행 목록을 조회했습니다."),
    // TUTORING200_4 · 200_5는 초대 페이지(#106) · 학생 상세(#110)가 쓴다.
    DRAFT_FOUND(HttpStatus.OK, "TUTORING200_6", "저장해 둔 과외를 조회했습니다."),
    CREATED(HttpStatus.CREATED, "TUTORING201_1", "과외가 만들어졌습니다."),
    DRAFT_SAVED(HttpStatus.CREATED, "TUTORING201_2", "과외 정보를 저장하고 구독 입금 확인을 요청했습니다."),
    ;

    private final HttpStatus status;
    private final String code;
    private final String message;
}
