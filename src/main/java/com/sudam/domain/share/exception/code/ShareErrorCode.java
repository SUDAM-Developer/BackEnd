package com.sudam.domain.share.exception.code;

import com.sudam.global.exception.code.BaseErrorCode;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;

@Getter
@RequiredArgsConstructor
public enum ShareErrorCode implements BaseErrorCode {

    UNSUPPORTED_KIND(HttpStatus.BAD_REQUEST, "SHARE400_1", "아직 지원하지 않는 공유 종류입니다."),
    SOURCE_ID_REQUIRED(HttpStatus.BAD_REQUEST, "SHARE400_2", "공유할 대상(sourceId)을 함께 보내 주세요."),
    NOT_MANUAL_SENDABLE_KIND(HttpStatus.BAD_REQUEST, "SHARE400_3", "[보냈어요]로 처리하지 않는 공유 종류입니다."),
    WEBHOOK_UNAUTHORIZED(HttpStatus.UNAUTHORIZED, "SHARE401_1", "카카오톡 공유 웹훅 인증에 실패했습니다."),
    RECIPIENT_NOT_FOUND(HttpStatus.NOT_FOUND, "SHARE404_1", "받는 사람을 찾을 수 없습니다."),
    SESSION_RECORD_NOT_FOUND(HttpStatus.NOT_FOUND, "SHARE404_2", "기록한 수업을 찾을 수 없습니다."),
    SHARE_NOT_FOUND(HttpStatus.NOT_FOUND, "SHARE404_3", "공유 기록을 찾을 수 없습니다."),
    RECIPIENT_REJECTED(HttpStatus.CONFLICT, "SHARE409_1", "수신을 거부한 받는 사람입니다."),
    HOMEWORK_EMPTY(HttpStatus.CONFLICT, "SHARE409_2", "다음 숙제가 없는 수업입니다."),
    NOT_FIRST_INVOICE(HttpStatus.CONFLICT, "SHARE409_3", "첫 교육비 청구가 아닙니다."),
    SHARE_DISMISSED(HttpStatus.CONFLICT, "SHARE409_4", "보내지 않기로 정리된 공유입니다."),
    STUDENT_HOMEWORK_BLOCKED(HttpStatus.CONFLICT, "SHARE409_5", "숙제 알림이 꺼져 있거나 보호자 동의가 없는 학생입니다."),
    STUDENT_INVITE_BLOCKED(HttpStatus.CONFLICT, "SHARE409_6", "만 14세 미만 학생은 학부모님 동의로 연결돼 초대를 보내지 않아요."),
    ;

    private final HttpStatus status;
    private final String code;
    private final String message;
}
