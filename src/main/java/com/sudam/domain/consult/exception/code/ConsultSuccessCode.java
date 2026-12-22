package com.sudam.domain.consult.exception.code;

import com.sudam.global.exception.code.BaseSuccessCode;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;

@Getter
@RequiredArgsConstructor
public enum ConsultSuccessCode implements BaseSuccessCode {

    CONSULT_STUDENT_FOUND(HttpStatus.OK, "CONSULT200_2", "상담 학생 정보가 성공적으로 조회되었습니다."),
    CONSULT_STUDENT_UPDATED(HttpStatus.OK, "CONSULT200_3", "상담 학생 정보가 성공적으로 수정되었습니다."),
    CONSULT_MEMO_EXTRACTED(HttpStatus.OK, "CONSULT200_4", "캡처에서 상담 메모 텍스트를 성공적으로 추출했습니다."),
    CONSULT_STUDENT_CREATED(HttpStatus.CREATED, "CONSULT201_1", "상담 학생 정보가 성공적으로 저장되었습니다."),
    ;

    private final HttpStatus status;
    private final String code;
    private final String message;
}
