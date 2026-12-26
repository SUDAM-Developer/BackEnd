package com.sudam.domain.tutoring.enums;

// 학생 상세 '받는 사람' 카드의 참여자별 상태. 위에서부터 먼저 맞는 값을 쓴다.
// '초대 안 함'은 값이 없다. 번호 없는 학생은 참여자 행 자체가 없어 프론트가 그린다.
public enum ReceiveStatus {
    LINK_REVOKED, // 링크 끔 (선생님이 링크를 껐다, link_token = NULL)
    NOT_RECEIVING, // 받지 않음 (receive_method = NONE)
    APP, // 앱으로 보는 중 (P1)
    GUARDIAN_CONSENT_PENDING, // 학부모 동의 대기 (중2 이하 · 학년 기타 학생, 보호자 동의 전)
    CONSENT_REJECTED, // 수신 거부
    INVITE_PENDING, // 초대 수락 대기
    LINK // 링크로 보는 중
}
