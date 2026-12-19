package com.sudam.domain.makeup.dto.request;

import com.sudam.domain.makeup.dto.request.CreateMakeupRequest.CandidateRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

public record ResendMakeupRequest(

        // 새로 고른 후보. 보강 요청 보내기와 같은 형식 · 개수
        @NotNull(message = "보강 후보를 골라 주세요.")
        @Size(min = 1, max = 3, message = "보강 후보는 1~3개 골라 주세요.")
        List<@Valid @NotNull(message = "보강 후보를 골라 주세요.") CandidateRequest> candidates
) {
}
