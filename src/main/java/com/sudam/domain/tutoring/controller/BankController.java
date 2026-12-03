package com.sudam.domain.tutoring.controller;

import com.sudam.domain.tutoring.dto.response.BankListResponse;
import com.sudam.domain.tutoring.exception.code.TutoringSuccessCode;
import com.sudam.domain.tutoring.service.BankService;
import com.sudam.global.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "은행", description = "계좌 등록용 은행 목록 API")
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/banks")
public class BankController {

    private final BankService bankService;

    @Operation(summary = "은행 목록",
            description = "과외 만들기 4/5 은행 선택 시트에 보여 줄 지원 은행 목록(코드 · 이름)을 화면 순서대로 돌려준다. "
                    + "'기타'(직접 입력)는 목록에 없다.")
    @GetMapping
    public ApiResponse<BankListResponse> findAll() {
        return ApiResponse.onSuccess(TutoringSuccessCode.BANKS_FOUND, bankService.findAll());
    }
}
