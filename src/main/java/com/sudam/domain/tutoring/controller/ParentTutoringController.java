package com.sudam.domain.tutoring.controller;

import com.sudam.domain.tutoring.dto.response.ParentTutoringResponse;
import com.sudam.domain.tutoring.exception.code.TutoringSuccessCode;
import com.sudam.domain.tutoring.service.ParentTutoringService;
import com.sudam.global.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "학부모 링크", description = "카카오톡 링크로 여는 학부모 화면 API (로그인 없음, 링크 토큰이 열쇠)")
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/links")
public class ParentTutoringController {

    private final ParentTutoringService parentTutoringService;

    @Operation(summary = "학부모 수업 계획서 · 과외 안내 열기",
            description = "초대 카카오톡 링크로 여는 L-07 화면. 선생님 · 과목 · 학생, 일정 · 교재 · 정산 방식, 다가오는 수업, "
                    + "숙제 알림 동의 칸을 돌려준다 (금액 · 계좌 · 연락처 없음). 처음 열면 초대 수락으로 처리한다. "
                    + "링크가 없거나 만료 · 폐기됐으면 PARTICIPANT404_1.")
    @GetMapping("/{token}")
    public ApiResponse<ParentTutoringResponse> get(@PathVariable String token) {
        return ApiResponse.onSuccess(TutoringSuccessCode.PARENT_TUTORING_FOUND, parentTutoringService.get(token));
    }
}
