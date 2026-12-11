package com.sudam.domain.makeup.controller;

import com.sudam.domain.makeup.dto.request.AnswerMakeupRequest;
import com.sudam.domain.makeup.dto.response.ParentMakeupResponse;
import com.sudam.domain.makeup.exception.code.MakeupSuccessCode;
import com.sudam.domain.makeup.service.ParentMakeupService;
import com.sudam.global.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 학부모 보강 날짜 선택 링크 화면용 API. 로그인 없이 참여자 링크 토큰으로 접근한다 (SecurityConfig.allowUris의 /api/v1/links/**).
 */
@Tag(name = "학부모 링크", description = "카카오톡 링크로 여는 학부모 화면 API (로그인 없음, 링크 토큰이 열쇠)")
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/links/{token}/makeup-requests")
public class ParentMakeupController {

    private final ParentMakeupService parentMakeupService;

    @Operation(summary = "학부모 보강 링크 열기",
            description = "휴강한 수업 날짜 · 보강 요청 상태 · 후보(만료 여부 포함)를 돌려주고, 처음 열면 초대 수락으로 처리한다. "
                    + "링크가 없거나 만료 · 폐기됐으면 PARTICIPANT404_1, 그 과외의 보강 요청이 아니면 MAKEUP404_2.")
    @GetMapping("/{makeupRequestId}")
    public ApiResponse<ParentMakeupResponse> get(@PathVariable String token, @PathVariable Long makeupRequestId) {
        return ApiResponse.onSuccess(MakeupSuccessCode.PARENT_MAKEUP_FOUND,
                parentMakeupService.get(token, makeupRequestId));
    }

    @Operation(summary = "학부모 보강 답변",
            description = "후보 하나로 확정(CANDIDATE, 보강 예정 회차 생성)하거나 다른 날짜를 요청(OTHER_DATE)한다. "
                    + "없는 · 지난 후보면 MAKEUP400_4, 이미 답한 요청이면 MAKEUP409_4. 응답은 조회와 같은 형식.")
    @PutMapping("/{makeupRequestId}/answer")
    public ApiResponse<ParentMakeupResponse> answer(@PathVariable String token,
                                                    @PathVariable Long makeupRequestId,
                                                    @Valid @RequestBody AnswerMakeupRequest request) {
        return ApiResponse.onSuccess(MakeupSuccessCode.PARENT_MAKEUP_ANSWERED,
                parentMakeupService.answer(token, makeupRequestId, request));
    }
}
