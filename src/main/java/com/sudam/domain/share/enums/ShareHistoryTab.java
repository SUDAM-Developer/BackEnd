package com.sudam.domain.share.enums;

// 발송 기록 탭. 예약됨 탭은 예약 발송이 없어 API로 조회하지 않는다.
public enum ShareHistoryTab {
    SENT, // 보냄: 보냈고 받는 사람이 아직 확인하지 않음
    CONFIRMED, // 확인함: 받는 사람이 링크를 열어 확인함 (리포트 열람 · 초대 수락 · 보강 답변 · 근황과 숙제 열람)
    NOT_SENT // 발송 전: 공유 창만 열고 보낸 것이 확인되지 않음 (REQUESTED)
}
