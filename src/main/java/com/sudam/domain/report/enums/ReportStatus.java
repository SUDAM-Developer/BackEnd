package com.sudam.domain.report.enums;

// 정산 리포트 발송 상태. 정산 때 GENERATED로 만들고(SettlementReport 생성자), 선생님 발송 확인이나 카카오 공유 웹훅(markSent)에서 SENT가 된다.
// SCHEDULED · FAILED는 예약 발송(P1) 전이라 아직 쓰지 않는다.
public enum ReportStatus {
    GENERATED, // 생성됨 (발송 전)
    SCHEDULED, // 예약 발송 대기 (P1)
    SENT, // 발송 완료. 이후 내용 고정
    FAILED // 예약 발송 실패 (P1)
}
