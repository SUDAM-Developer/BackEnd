package com.sudam.domain.tutoring.dto.response;

import com.sudam.domain.tutoring.dto.request.TutoringCreateRequest;
import com.sudam.domain.tutoring.enums.TutoringDraftCardStatus;

import java.time.LocalDateTime;

/**
 * 학생 탭 '저장해 둔 과외' 카드 (GET /tutoring-drafts/current, 7.1.1).
 *
 * @param status           PENDING 승인 대기 / APPROVED [이어서 만들기] / REJECTED [다시 입금했어요] / PAYMENT_REQUIRED 그 외
 * @param paymentRequestId 가장 최근 구독 결제 요청 ID (없으면 null)
 * @param savedAt          마지막으로 저장한 시각
 * @param payload          저장한 과외 만들기 입력값. [이어서 만들기]는 이 값에 draftId를 붙여 POST /tutorings로 보낸다
 */
public record TutoringDraftResponse(
        Long draftId,
        String studentName,
        TutoringDraftCardStatus status,
        Long paymentRequestId,
        LocalDateTime savedAt,
        TutoringCreateRequest payload
) {
}
