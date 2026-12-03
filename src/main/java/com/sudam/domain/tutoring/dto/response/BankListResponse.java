package com.sudam.domain.tutoring.dto.response;

import com.sudam.domain.tutoring.enums.Bank;
import java.util.Arrays;
import java.util.List;

// 은행 선택 시트에 보여 줄 지원 은행 목록. 순서가 곧 화면 순서이고, '기타'(직접 입력)는 목록에 없다.
public record BankListResponse(List<BankItem> banks) {

    public static BankListResponse from(Bank[] banks) {
        return new BankListResponse(Arrays.stream(banks).map(BankItem::from).toList());
    }

    // code는 과외 만들기 account.bankCode에 그대로 보낸다. 프론트는 code로 로고를 찾는다.
    public record BankItem(String code, String name) {

        static BankItem from(Bank bank) {
            return new BankItem(bank.getCode(), bank.getDisplayName());
        }
    }
}
