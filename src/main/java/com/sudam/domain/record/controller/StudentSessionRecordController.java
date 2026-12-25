package com.sudam.domain.record.controller;

import com.sudam.domain.record.dto.response.SessionHomeworkResponse;
import com.sudam.domain.record.exception.code.RecordSuccessCode;
import com.sudam.domain.record.service.SessionRecordLinkService;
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
@RequestMapping("/api/v1/student-links/{token}/sessions")
public class StudentSessionRecordController {

    private final SessionRecordLinkService sessionRecordLinkService;

    @Operation(summary = "학생 다음 숙제 열기",
            description = "학생 카톡 [숙제 보기]로 여는 화면. 학부모 화면과 같이 기록한 회차의 교재와 다음 숙제를 돌려준다. "
                    + "처음 열면 초대 수락으로 처리한다. 링크가 없거나 만료 · 폐기됐거나 학생이 아니면 PARTICIPANT404_1, "
                    + "그 과외의 기록한 회차가 아니면 RECORD404_5. 다음 숙제가 비어 있으면 nextHomework가 null이다.")
    @GetMapping("/{sessionId}/homework")
    public ApiResponse<SessionHomeworkResponse> getHomework(@PathVariable String token, @PathVariable Long sessionId) {
        return ApiResponse.onSuccess(RecordSuccessCode.HOMEWORK_FOUND,
                sessionRecordLinkService.getHomeworkForStudent(token, sessionId));
    }
}
