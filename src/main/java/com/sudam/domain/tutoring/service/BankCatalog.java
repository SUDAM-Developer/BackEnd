package com.sudam.domain.tutoring.service;

import com.sudam.domain.tutoring.enums.Bank;
import java.util.Arrays;
import java.util.Optional;

// 은행 이름 문자열을 지원 은행 목록에서 찾는 상태 없는 유틸리티.
public final class BankCatalog {

    private static final String BANK_SUFFIX = "은행";

    private BankCatalog() {
    }

    // 괄호 표기 · 모든 공백 · 끝의 '은행' 하나를 제거한 뒤, 같은 정규화를 거친 표시 이름과 비교한다.
    public static Optional<Bank> find(String bankName) {
        if (bankName == null) {
            return Optional.empty();
        }
        String normalized = normalize(bankName);
        if (normalized.isEmpty()) {
            return Optional.empty();
        }
        return Arrays.stream(Bank.values())
                .filter(bank -> normalize(bank.getDisplayName()).equals(normalized))
                .findFirst();
    }

    // 금융결제원 코드가 정확히 같은 은행을 찾는다. 저장된 bank_code를 목록 표시 이름으로 바꿀 때 쓴다.
    public static Optional<Bank> findByCode(String code) {
        if (code == null || code.isEmpty()) {
            return Optional.empty();
        }
        return Arrays.stream(Bank.values())
                .filter(bank -> bank.getCode().equals(code))
                .findFirst();
    }

    // 이전 앱은 'iM뱅크(대구)'처럼 괄호로 지역 · 옛 이름을 덧붙여 보낸다. 괄호 부분은 은행을 가리지 않으므로 지운다.
    private static String normalize(String name) {
        String stripped = name.replaceAll("[(（][^)）]*[)）]", "")
                .replaceAll("[\\s\\u00A0]+", "");
        return stripped.endsWith(BANK_SUFFIX)
                ? stripped.substring(0, stripped.length() - BANK_SUFFIX.length())
                : stripped;
    }
}
