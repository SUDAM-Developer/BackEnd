package com.sudam.domain.curriculum.exception.code;

import com.sudam.global.exception.code.BaseSuccessCode;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;

@Getter
@RequiredArgsConstructor
public enum CurriculumSuccessCode implements BaseSuccessCode {

    GENERATED(HttpStatus.OK, "CURRICULUM200_1", "커리큘럼 초안을 만들었습니다."),
    FOUND(HttpStatus.OK, "CURRICULUM200_2", "커리큘럼을 조회했습니다."),
    EDITED(HttpStatus.OK, "CURRICULUM200_3", "커리큘럼을 고쳤습니다."),
    HANDED_OFF(HttpStatus.OK, "CURRICULUM200_4", "과외 만들기에 채울 값을 조회했습니다."),
    TUTORING_LINKED(HttpStatus.OK, "CURRICULUM200_5", "커리큘럼을 과외에 연결했습니다."),
    ;

    private final HttpStatus status;
    private final String code;
    private final String message;
}
