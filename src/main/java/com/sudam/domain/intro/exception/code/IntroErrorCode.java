package com.sudam.domain.intro.exception.code;

import com.sudam.global.exception.code.BaseErrorCode;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;

@Getter
@RequiredArgsConstructor
public enum IntroErrorCode implements BaseErrorCode {

    INTRO_LOCKED(HttpStatus.FORBIDDEN, "INTRO403_1", "소개서 전문은 결제가 확인된 뒤에 고치고 복사할 수 있어요."),
    INTRO_NOT_FOUND(HttpStatus.NOT_FOUND, "INTRO404_1", "소개서를 찾을 수 없습니다."),
    SECTION_NOT_FOUND(HttpStatus.NOT_FOUND, "INTRO404_2", "소개서 칸을 찾을 수 없습니다."),
    TEACHER_PROFILE_NOT_FOUND(HttpStatus.NOT_FOUND, "INTRO404_3", "선생님 프로필을 찾을 수 없습니다."),
    INTRO_GENERATING(HttpStatus.CONFLICT, "INTRO409_1", "소개서를 만드는 중이에요. 잠시 후 다시 시도해 주세요."),
    ;

    private final HttpStatus status;
    private final String code;
    private final String message;
}
