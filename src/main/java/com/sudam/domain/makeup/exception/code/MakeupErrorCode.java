package com.sudam.domain.makeup.exception.code;

import com.sudam.global.exception.code.BaseErrorCode;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;

@Getter
@RequiredArgsConstructor
public enum MakeupErrorCode implements BaseErrorCode {

    PAST_CANDIDATE_DATE(HttpStatus.BAD_REQUEST, "MAKEUP400_1", "내일 이후 날짜만 고를 수 있습니다."),
    INVALID_CANDIDATE_TIME(HttpStatus.BAD_REQUEST, "MAKEUP400_2", "보강 후보 시각은 09:00~22:00 사이 30분 단위여야 합니다."),
    DUPLICATE_CANDIDATE(HttpStatus.BAD_REQUEST, "MAKEUP400_3", "같은 보강 후보가 중복되었습니다."),
    UNAVAILABLE_CANDIDATE(HttpStatus.BAD_REQUEST, "MAKEUP400_4", "고를 수 없는 보강 후보입니다."),
    LESSON_NOT_FOUND(HttpStatus.NOT_FOUND, "MAKEUP404_1", "수업 회차를 찾을 수 없습니다."),
    MAKEUP_REQUEST_NOT_FOUND(HttpStatus.NOT_FOUND, "MAKEUP404_2", "보강 요청을 찾을 수 없습니다."),
    CANDIDATE_TIME_TAKEN(HttpStatus.CONFLICT, "MAKEUP409_1", "같은 시각에 다른 수업이 있습니다."),
    NO_RECEIVABLE_PARENT(HttpStatus.CONFLICT, "MAKEUP409_2", "보강 날짜를 물어볼 학부모님이 없어요."),
    NOT_REQUESTABLE_LESSON(HttpStatus.CONFLICT, "MAKEUP409_3", "보강을 요청할 수 없는 수업입니다."),
    ALREADY_ANSWERED(HttpStatus.CONFLICT, "MAKEUP409_4", "이미 답변한 보강 요청입니다."),
    OPEN_CANDIDATES_LEFT(HttpStatus.CONFLICT, "MAKEUP409_5", "아직 고를 수 있는 보강 후보가 있습니다."),
    ;

    private final HttpStatus status;
    private final String code;
    private final String message;
}
