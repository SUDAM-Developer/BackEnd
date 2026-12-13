package com.sudam.domain.payment.dto.response;

import com.sudam.domain.payment.enums.PaymentProduct;

/**
 * 결제 · 입금 안내 (T-31, 구독은 T-33 시트). GET /payment-requests/checkout.
 *
 * @param product             상품
 * @param productName         상품 이름 ('소개서 전문 + 커리큘럼' 등)
 * @param amount              결제 금액
 * @param depositorName       입금자명 = 선생님 프로필 이름
 * @param account             수담 입금 계좌
 * @param introUnlocked       소개서 전문이 이미 열렸는지
 * @param bundleUpgradeAmount 이용권 결제에서 소개서가 아직 안 열렸을 때 묶음 가격 ('소개서 전문도 함께 받기' 카드). 아니면 null
 * @param pendingRequestId    같은 상품이 이미 승인 대기면 그 요청 ID (프론트는 T-32 입금 확인으로 바로 간다). 없으면 null
 */
public record CheckoutResponse(
        PaymentProduct product,
        String productName,
        int amount,
        String depositorName,
        Account account,
        boolean introUnlocked,
        Integer bundleUpgradeAmount,
        Long pendingRequestId
) {

    public record Account(String bankName, String accountNumber, String accountHolder) {
    }
}
