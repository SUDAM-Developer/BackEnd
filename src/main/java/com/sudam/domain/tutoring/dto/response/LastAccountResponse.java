package com.sudam.domain.tutoring.dto.response;

// 지난 과외 계좌. 과외 만들기 요청의 account에 그대로 다시 보낼 수 있는 형태다. 과외가 없으면 account가 null이다.
public record LastAccountResponse(Account account) {

    public static LastAccountResponse empty() {
        return new LastAccountResponse(null);
    }

    // bankName은 은행 코드가 목록에 있으면 목록 표시 이름, 아니면 저장된 이름. accountNumber는 복호화한 숫자 전체.
    public record Account(String bankName, String accountNumber, String accountHolder, Long fromTutoringId) {
    }
}
