package com.sudam.domain.home.controller;

import com.sudam.domain.home.dto.response.HomeTodoResponse;
import com.sudam.domain.home.exception.code.HomeSuccessCode;
import com.sudam.domain.home.service.HomeTodoService;
import com.sudam.global.ApiResponse;
import com.sudam.global.security.oauth2.CustomOAuth2User;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "홈", description = "홈 할 일")
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/home")
public class HomeController {

    private final HomeTodoService homeTodoService;

    @Operation(summary = "홈 할 일 조회",
            description = "T-09 홈 '할 일' 4줄(미기록 수업 · 안 보낸 카톡 · 발송 대기 정산 리포트 · 미입금)의 건수를 준다. "
                    + "미기록은 수업 중 과외의 최근 7일(오늘 포함) 정규 회차 중 기록 · 휴강하지 않은 것이다(오늘 회차는 끝난 뒤부터). "
                    + "oldestUnsentShare는 '안 보낸 카톡'을 누르면 다시 열 가장 오래된 공유이고, 0건이면 null이다.")
    @GetMapping("/todos")
    public ApiResponse<HomeTodoResponse> findTodos(@AuthenticationPrincipal CustomOAuth2User principal) {
        return ApiResponse.onSuccess(HomeSuccessCode.TODOS_FOUND, homeTodoService.findTodos(principal.getUserId()));
    }
}
