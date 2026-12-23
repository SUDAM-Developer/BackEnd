package com.sudam.domain.intro.exception.code;

import com.sudam.global.exception.code.BaseSuccessCode;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;

@Getter
@RequiredArgsConstructor
public enum IntroSuccessCode implements BaseSuccessCode {

    INPUTS_SAVED(HttpStatus.OK, "INTRO200_1", "소개서 입력을 저장했습니다."),
    INTRO_FOUND(HttpStatus.OK, "INTRO200_2", "소개서를 조회했습니다."),
    SECTION_EDITED(HttpStatus.OK, "INTRO200_3", "소개서 칸을 고쳤습니다."),
    LENGTH_CHANGED(HttpStatus.OK, "INTRO200_4", "소개서 길이를 바꿨습니다."),
    COPIED(HttpStatus.OK, "INTRO200_5", "소개서 복사를 기록했습니다."),
    GENERATED(HttpStatus.OK, "INTRO200_6", "소개서를 만들었습니다."),
    DRAFT_SAVED(HttpStatus.OK, "INTRO200_7", "작성 중인 소개서 입력을 임시 저장했습니다."),
    ;

    private final HttpStatus status;
    private final String code;
    private final String message;
}
