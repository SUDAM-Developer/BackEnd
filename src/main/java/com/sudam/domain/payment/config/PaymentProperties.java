package com.sudam.domain.payment.config;

import com.sudam.domain.payment.enums.PaymentProduct;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.Map;

/**
 * 결제 설정값 (sudam.payment). 가격 · 유예 일수 · 수담 입금 계좌는 DB에 두지 않는다 (ERD 공통 규칙).
 *
 * @param prices    상품별 가격 (원). 결제 요청에는 그때 금액을 복사해 둔다
 * @param graceDays 구독 결제일 뒤 유예 일수
 * @param account   수담 입금 계좌. 개인 계좌라 .env에서 읽는다
 */
@ConfigurationProperties(prefix = "sudam.payment")
public record PaymentProperties(Map<PaymentProduct, Integer> prices, int graceDays, DepositAccount account) {

    public record DepositAccount(String bankName, String accountNumber, String accountHolder) {
    }

    public int priceOf(PaymentProduct product) {
        Integer price = prices.get(product);
        if (price == null) {
            throw new IllegalStateException("sudam.payment.prices에 가격이 없습니다: " + product);
        }
        return price;
    }
}
