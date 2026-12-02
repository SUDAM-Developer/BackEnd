package com.sudam.domain.tutoring.service;

import com.sudam.domain.tutoring.dto.response.BankListResponse;
import com.sudam.domain.tutoring.enums.Bank;
import org.springframework.stereotype.Service;

// 은행 목록의 기준은 Bank enum 하나다. 프론트도 이 목록을 받아 쓰므로 은행 추가 · 이름 변경은 enum만 고친다.
@Service
public class BankService {

    public BankListResponse findAll() {
        return BankListResponse.from(Bank.values());
    }
}
