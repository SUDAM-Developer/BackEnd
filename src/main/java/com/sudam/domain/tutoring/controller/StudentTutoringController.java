package com.sudam.domain.tutoring.controller;

import com.sudam.domain.tutoring.dto.response.StudentTutoringResponse;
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

@Tag(name = "학생 링크", description = "카카오톡 링크로 여는 학생 화면 API (로그인 없음, 학생 링크 토큰이 열쇠)")
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/student-links")
public class StudentTutoringController {

    private final ParentTutoringService parentTutoringService;

    @Operation(summary = "학생 링크 열기",
            description = "학생 초대 · 숙제 카카오톡 링크(/s/{token})로 여는 화면. 선생님 · 과목 · 학생과 다가오는 수업을 돌려준다 "
                    + "(금액 · 계좌 · 연락처 없음). 처음 열면 초대 수락으로 처리한다. "
                    + "링크가 없거나 만료 · 폐기됐거나 학생 토큰이 아니면 PARTICIPANT404_1.")
    @GetMapping("/{token}")
    public ApiResponse<StudentTutoringResponse> get(@PathVariable String token) {
        return ApiResponse.onSuccess(TutoringSuccessCode.STUDENT_TUTORING_FOUND, parentTutoringService.getForStudent(token));
    }
}
