package com.sudam.domain.payment.dto.response;

import java.util.List;

/**
 * 관리자 결제 요청 목록 한 쪽.
 *
 * @param page       0부터 시작하는 쪽 번호
 * @param totalCount 조건에 맞는 전체 건수
 * @param hasNext    다음 쪽이 있는지
 */
public record AdminPaymentRequestPageResponse(
        List<AdminPaymentRequestResponse> items,
        int page,
        int size,
        long totalCount,
        boolean hasNext
) {
}
