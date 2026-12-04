package com.sudam.domain.share.dto.request;

import com.sudam.domain.share.enums.ShareKind;
import jakarta.validation.constraints.NotNull;

public record CreateShareRequest(

        @NotNull(message = "공유 종류를 골라 주세요.")
        ShareKind kind, // 공유 종류 ex) INVITE(과외 초대), LESSON_PLAN(수업 계획서), LESSON_UPDATE(오늘 근황) 등

        // 원인 데이터 ID
        // SETTLEMENT_REPORT = report_id, PAYMENT_RESEND · FIRST_INVOICE = invoice_id, LESSON_UPDATE · HOMEWORK = session_id.
        // INVITE · INVITE_RESEND는 원인이 없어 받지 않는다 (보내도 무시)
        Long sourceId,

        @NotNull(message = "받는 사람을 골라 주세요.")
        Long participantId // 받는 사람 (참여자 ID)
) {}
