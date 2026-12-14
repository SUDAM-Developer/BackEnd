package com.sudam.domain.session.exception.code;

import com.sudam.global.exception.code.BaseErrorCode;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;

@Getter
@RequiredArgsConstructor
public enum SessionErrorCode implements BaseErrorCode {

    SESSION_NOT_FOUND(HttpStatus.NOT_FOUND, "SESSION404_1", "수업 회차를 찾을 수 없습니다."),
    ALREADY_RECORDED(HttpStatus.CONFLICT, "SESSION409_1", "이미 기록한 수업은 휴강할 수 없습니다."),
    ALREADY_CANCELED(HttpStatus.CONFLICT, "SESSION409_2", "이미 휴강한 수업입니다."),
    ALREADY_SETTLED(HttpStatus.CONFLICT, "SESSION409_3", "이미 정산된 날짜의 수업은 휴강할 수 없습니다."),
    INVALID_CHANGE_TIME(HttpStatus.BAD_REQUEST, "SESSION400_1", "시작 시각은 09:00~22:00 사이 30분 단위로, 지금과 다른 시각을 골라 주세요."),
    TIME_CHANGE_NOT_FOUND(HttpStatus.NOT_FOUND, "SESSION404_2", "시간 바꾸기 요청을 찾을 수 없습니다."),
    NOT_CHANGEABLE_LESSON(HttpStatus.CONFLICT, "SESSION409_4", "지난 수업이나 기록 · 휴강한 수업은 시간을 바꿀 수 없어요."),
    CHANGE_TIME_TAKEN(HttpStatus.CONFLICT, "SESSION409_5", "같은 날 다른 수업과 시간이 겹쳐요."),
    NO_ACCEPTED_PARENT(HttpStatus.CONFLICT, "SESSION409_6", "학부모님이 초대를 수락하면 보낼 수 있어요."),
    TIME_CHANGE_NOT_REQUESTED(HttpStatus.CONFLICT, "SESSION409_7", "이미 반영했거나 취소된 시간 바꾸기 요청입니다."),
    ;

    private final HttpStatus status;
    private final String code;
    private final String message;
}
