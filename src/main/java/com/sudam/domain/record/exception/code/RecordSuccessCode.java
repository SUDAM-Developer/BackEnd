package com.sudam.domain.record.exception.code;

import com.sudam.global.exception.code.BaseSuccessCode;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;

@Getter
@RequiredArgsConstructor
public enum RecordSuccessCode implements BaseSuccessCode {

    RECORD_SAVED(HttpStatus.CREATED, "RECORD201_1", "수업 기록을 저장했습니다."),
    RECORD_FORM_FOUND(HttpStatus.OK, "RECORD200_1", "기록 화면 정보를 조회했습니다."),
    RECORD_UPDATED(HttpStatus.OK, "RECORD200_2", "수업 기록을 수정했습니다."),
    PARENT_LESSON_UPDATE_FOUND(HttpStatus.OK, "RECORD200_3", "수업 근황을 조회했습니다."),
    HOMEWORK_FOUND(HttpStatus.OK, "RECORD200_4", "다음 숙제를 조회했습니다."),
    ;

    private final HttpStatus status;
    private final String code;
    private final String message;
}
