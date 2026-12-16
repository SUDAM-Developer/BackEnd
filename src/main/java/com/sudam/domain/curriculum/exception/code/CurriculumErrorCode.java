package com.sudam.domain.curriculum.exception.code;

import com.sudam.global.exception.code.BaseErrorCode;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;

@Getter
@RequiredArgsConstructor
public enum CurriculumErrorCode implements BaseErrorCode {

    INVALID_EDIT_TARGET(HttpStatus.BAD_REQUEST, "CURRICULUM400_1", "이 커리큘럼에 없는 교재나 단계예요."),
    // 프론트: 결제 화면(커리큘럼 이용권 9,900원) + 토스트 '커리큘럼은 커리큘럼 이용권으로 받아요' (11.3.1)
    PASS_REQUIRED(HttpStatus.PAYMENT_REQUIRED, "CURRICULUM402_1", "커리큘럼은 커리큘럼 이용권으로 받아요."),
    // 프론트: 토스트만, 이동 없음 (11.3.1)
    PASS_PAYMENT_PENDING(HttpStatus.PAYMENT_REQUIRED, "CURRICULUM402_2", "입금 확인 중이에요. 확인되면 커리큘럼을 받을 수 있어요."),
    CURRICULUM_NOT_FOUND(HttpStatus.NOT_FOUND, "CURRICULUM404_1", "커리큘럼을 찾을 수 없습니다."),
    GENERATING(HttpStatus.CONFLICT, "CURRICULUM409_1", "커리큘럼을 만드는 중이에요. 잠시 후 다시 시도해 주세요."),
    TUTORING_LINKED(HttpStatus.CONFLICT, "CURRICULUM409_2", "과외를 만든 커리큘럼은 다시 만들 수 없어요."),
    ALREADY_HANDED_OFF(HttpStatus.CONFLICT, "CURRICULUM409_3", "이미 과외로 만든 커리큘럼이에요."),
    ;

    private final HttpStatus status;
    private final String code;
    private final String message;
}
