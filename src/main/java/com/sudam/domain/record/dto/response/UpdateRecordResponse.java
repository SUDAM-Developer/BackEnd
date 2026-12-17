package com.sudam.domain.record.dto.response;

// 기록 수정 응답
public record UpdateRecordResponse(
        Long sessionId,
        boolean reportRecalculated // 발송 전 리포트를 다시 계산했는지
){}
