package com.sudam.domain.payment.enums;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/**
 * 수담 결제 상품 (11.5.1 · 1.2.2). 가격은 설정값(sudam.payment.prices)이다.
 */
@Getter
@RequiredArgsConstructor
public enum PaymentProduct {

    BUNDLE("소개서 전문 + 커리큘럼"),
    CURRICULUM_PASS("커리큘럼 이용권"),
    SUBSCRIPTION("구독"),
    ;

    private final String displayName;
}
