package com.sudam.domain.tutoring.exception.code;

import com.sudam.global.exception.code.BaseErrorCode;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;

@Getter
@RequiredArgsConstructor
public enum TutoringErrorCode implements BaseErrorCode {
    // BAD_REQUEST(400)
    SCHEDULE_DUPLICATE_DAY(HttpStatus.BAD_REQUEST, "TUTORING400_1", "같은 요일 일정이 두 번 들어갔습니다."),
    INVALID_LESSON_TIME(HttpStatus.BAD_REQUEST, "TUTORING400_2", "수업 시간을 확인해 주세요. 수업은 10분 단위어야 해요."),
    DUPLICATE_PHONE(HttpStatus.BAD_REQUEST, "TUTORING400_3", "같은 번호가 두 번 들어갔습니다."),
    UNSUPPORTED_FIELD(HttpStatus.BAD_REQUEST, "TUTORING400_4", "아직 지원하지 않는 항목입니다."),
    INVALID_INPUT(HttpStatus.BAD_REQUEST, "TUTORING400_5", "입력값을 확인해 주세요."),
    UNSUPPORTED_BANK_CODE(HttpStatus.BAD_REQUEST, "TUTORING400_6", "지원하지 않는 은행 코드입니다."),
    SAME_TUITION_FEE(HttpStatus.BAD_REQUEST, "TUTORING400_7", "지금과 같은 수업료입니다."),
    STUDENT_PHONE_REQUIRED(HttpStatus.BAD_REQUEST, "TUTORING400_8", "학생 초대 전이라 숙제 알림을 켤 수 없어요."),

    // PAYMENT_REQUIRED(402)
    SUBSCRIPTION_REQUIRED(HttpStatus.PAYMENT_REQUIRED, "TUTORING402_1", "두 번째 학생부터는 구독이 필요해요."),
    SUBSCRIPTION_PENDING(HttpStatus.PAYMENT_REQUIRED, "TUTORING402_2", "구독 입금을 확인하고 있어요. 확인되면 이어서 만들 수 있어요."),

    // NOT_FOUND(404)
    TEACHER_PROFILE_NOT_FOUND(HttpStatus.NOT_FOUND, "TUTORING404_1", "선생님 프로필을 찾을 수 없습니다."),
    TUTORING_NOT_FOUND(HttpStatus.NOT_FOUND, "TUTORING404_2", "과외를 찾을 수 없습니다."),
    DRAFT_NOT_FOUND(HttpStatus.NOT_FOUND, "TUTORING404_3", "저장해 둔 과외를 찾을 수 없습니다."),
    PARTICIPANT_NOT_FOUND(HttpStatus.NOT_FOUND, "TUTORING404_4", "받는 사람을 찾을 수 없습니다."),

    // CONFLICT(409)
    DRAFT_NOT_NEEDED(HttpStatus.CONFLICT, "TUTORING409_1", "구독 없이 바로 과외를 만들 수 있어요."),
    TUTORING_ENDED(HttpStatus.CONFLICT, "TUTORING409_2", "이미 종료된 과외입니다."),
    GUARDIAN_CONSENT_NOT_NEEDED(HttpStatus.CONFLICT, "TUTORING409_3", "자녀 알림 동의가 필요 없는 과외입니다."),
    SCHEDULE_OVERLAP(HttpStatus.CONFLICT, "TUTORING409_4", "현재 진행 중인 수업 시간과 겹쳐요."),
    TEXTBOOK_LIMIT(HttpStatus.CONFLICT, "TUTORING409_5", "교재는 5권까지 등록할 수 있어요."),
    LINK_ALREADY_ACTIVE(HttpStatus.CONFLICT, "TUTORING409_6", "이미 링크가 켜져 있어요."),
    ;

    private final HttpStatus status;
    private final String code;
    private final String message;
}
