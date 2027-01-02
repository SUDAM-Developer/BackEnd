package com.sudam.domain.tutoring.exception.code;

import com.sudam.global.exception.code.BaseSuccessCode;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;

@Getter
@RequiredArgsConstructor
public enum TutoringSuccessCode implements BaseSuccessCode {

    LAST_ACCOUNT_FOUND(HttpStatus.OK, "TUTORING200_1", "지난 과외 계좌를 조회했습니다."),
    LIST_FOUND(HttpStatus.OK, "TUTORING200_2", "학생 목록을 조회했습니다."),
    BANKS_FOUND(HttpStatus.OK, "TUTORING200_3", "은행 목록을 조회했습니다."),
    PARENT_TUTORING_FOUND(HttpStatus.OK, "TUTORING200_4", "수업 계획서를 조회했습니다."),
    DETAIL_FOUND(HttpStatus.OK, "TUTORING200_5", "학생 상세를 조회했습니다."),
    DRAFT_FOUND(HttpStatus.OK, "TUTORING200_6", "저장해 둔 과외를 조회했습니다."),
    SETTINGS_UPDATED(HttpStatus.OK, "TUTORING200_7", "공유 설정을 바꿨습니다."),
    ENDED(HttpStatus.OK, "TUTORING200_8", "수업이 성공적으로 종료되었습니다."),
    STUDENT_TUTORING_FOUND(HttpStatus.OK, "TUTORING200_9", "학생 링크 화면을 조회했습니다."),
    GUARDIAN_CONSENT_AGREED(HttpStatus.OK, "TUTORING200_10", "자녀 알림 동의를 저장했습니다."),
    DRAFT_DELETED(HttpStatus.OK, "TUTORING200_11", "저장해 둔 과외를 지웠습니다."),
    GUARDIAN_CONSENT_WITHDRAWN(HttpStatus.OK, "TUTORING200_12", "자녀 알림 동의를 철회했습니다."),
    LINK_REVOKED(HttpStatus.OK, "TUTORING200_13", "링크를 껐습니다."),
    STUDENT_PHONE_SAVED(HttpStatus.OK, "TUTORING200_14", "학생 번호를 저장했습니다."),
    PARENT_PHONE_SAVED(HttpStatus.OK, "TUTORING200_15", "학부모 번호를 저장했습니다."),
    CREATED(HttpStatus.CREATED, "TUTORING201_1", "과외가 만들어졌습니다."),
    DRAFT_SAVED(HttpStatus.CREATED, "TUTORING201_2", "과외 정보를 저장하고 구독 입금 확인을 요청했습니다."),
    TUITION_SCHEDULED(HttpStatus.CREATED, "TUTORING201_3", "수업료 변경이 다음 사이클부터 적용되도록 저장되었습니다."),
    TEXTBOOK_ADDED(HttpStatus.CREATED, "TUTORING201_4", "교재를 추가했습니다."),
    LINK_REISSUED(HttpStatus.CREATED, "TUTORING201_5", "새 링크를 만들었습니다."),
    ;

    private final HttpStatus status;
    private final String code;
    private final String message;
}
