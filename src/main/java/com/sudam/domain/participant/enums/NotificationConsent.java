package com.sudam.domain.participant.enums;

// 초대 수락 (9.1.2). 학부모가 링크를 처음 열면 수락으로 본다 (Hi-fi L-07). 동의 · 거부를 고르는 화면은 없다.
public enum NotificationConsent {
    PENDING, // 초대 수락 대기 (링크 열기 전)
    AGREED, // 링크를 열어 초대 수락
    REJECTED // 수신 거부 (지금은 만드는 경로가 없고 발송 차단에만 쓴다)
}
