package com.sudam.domain.consult.exception.code;

import com.sudam.global.exception.code.BaseErrorCode;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;

@Getter
@RequiredArgsConstructor
public enum ConsultErrorCode implements BaseErrorCode {

    CAPTURE_IMAGE_INVALID(HttpStatus.BAD_REQUEST, "CONSULT400_1", "PNG나 JPG 이미지를 올려 주세요."),
    CAPTURE_TEXT_NOT_FOUND(HttpStatus.BAD_REQUEST, "CONSULT400_2",
            "캡처에서 상담 내용을 찾지 못했어요. 대화가 잘 보이는 캡처로 다시 올려 주세요."),
    CONSULT_STUDENT_NOT_FOUND(HttpStatus.NOT_FOUND, "CONSULT404_1", "상담 학생 정보를 찾을 수 없습니다."),
    TEACHER_PROFILE_NOT_FOUND(HttpStatus.NOT_FOUND, "CONSULT404_2", "선생님 프로필을 찾을 수 없습니다."),
    TARGET_TUTORING_NOT_FOUND(HttpStatus.NOT_FOUND, "CONSULT404_3", "수업 중인 과외를 찾을 수 없습니다."),
    CONSULT_STUDENT_READ_ONLY(HttpStatus.CONFLICT, "CONSULT409_1", "과외로 만든 학생 정보는 고칠 수 없어요."),
    TARGET_TUTORING_HAS_CURRICULUM(HttpStatus.CONFLICT, "CONSULT409_2", "이미 커리큘럼이 있는 과외예요."),
    TARGET_TUTORING_IN_PROGRESS(HttpStatus.CONFLICT, "CONSULT409_3",
            "이 학생의 커리큘럼을 이미 준비하고 있어요. 학생 상세에서 이어서 진행해 주세요."),
    ;

    private final HttpStatus status;
    private final String code;
    private final String message;
}
