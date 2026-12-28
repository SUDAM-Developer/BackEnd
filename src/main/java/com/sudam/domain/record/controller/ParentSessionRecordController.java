package com.sudam.domain.record.controller;

import com.sudam.domain.record.dto.response.ParentLessonUpdateResponse;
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

@Tag(name = "학부모 링크", description = "카카오톡 링크로 여는 학부모 화면 API (로그인 없음, 링크 토큰이 열쇠)")
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/links/{token}/sessions")
public class ParentSessionRecordController {

    private final SessionRecordLinkService sessionRecordLinkService;

    @Operation(summary = "학부모 수업 근황 열기",
            description = "카톡 [근황 보기]로 여는 화면. 기록한 회차의 수업 현황(n/N) · 이해도 · 지난 숙제 · 오늘 진도 · 다음 숙제와, "
                    + "그 전 근황 최근 3회(날짜 · 교재별 진도)를 돌려준다. 처음 열면 초대 수락으로 처리한다. "
                    + "관찰 메모는 비공개라 observationMemo는 항상 null이다. "
                    + "링크가 없거나 만료 · 폐기됐으면 PARTICIPANT404_1, 그 과외의 기록한 회차가 아니면 RECORD404_5.")
    @GetMapping("/{sessionId}/lesson-update")
    public ApiResponse<ParentLessonUpdateResponse> getLessonUpdate(@PathVariable String token,
                                                                   @PathVariable Long sessionId) {
        return ApiResponse.onSuccess(RecordSuccessCode.PARENT_LESSON_UPDATE_FOUND,
                sessionRecordLinkService.getLessonUpdate(token, sessionId));
    }

    @Operation(summary = "학부모 다음 숙제 열기",
            description = "카톡 [숙제 보기]로 여는 화면. 기록한 회차의 교재와 다음 숙제를 돌려준다 (이해도 없음). "
                    + "처음 열면 초대 수락으로 처리한다. 링크가 없거나 만료 · 폐기됐으면 PARTICIPANT404_1, "
                    + "그 과외의 기록한 회차가 아니면 RECORD404_5. 다음 숙제가 비어 있으면 nextHomework가 null이다.")
    @GetMapping("/{sessionId}/homework")
    public ApiResponse<SessionHomeworkResponse> getHomework(@PathVariable String token, @PathVariable Long sessionId) {
        return ApiResponse.onSuccess(RecordSuccessCode.HOMEWORK_FOUND,
                sessionRecordLinkService.getHomework(token, sessionId));
    }
}
