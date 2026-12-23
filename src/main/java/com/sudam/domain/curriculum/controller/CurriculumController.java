package com.sudam.domain.curriculum.controller;

import com.sudam.domain.curriculum.dto.request.CurriculumEditRequest;
import com.sudam.domain.curriculum.dto.response.CurriculumHandoffResponse;
import com.sudam.domain.curriculum.dto.response.CurriculumResponse;
import com.sudam.domain.curriculum.exception.code.CurriculumSuccessCode;
import com.sudam.domain.curriculum.service.CurriculumGenerationService;
import com.sudam.domain.curriculum.service.CurriculumHandoffService;
import com.sudam.domain.curriculum.service.CurriculumService;
import com.sudam.domain.curriculum.service.CurriculumTutoringLinkService;
import com.sudam.global.ApiResponse;
import com.sudam.global.security.oauth2.CustomOAuth2User;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "커리큘럼", description = "커리큘럼 AI 초안 · 보기 · 고치기 API")
@RestController
@RequiredArgsConstructor
public class CurriculumController {

    private final CurriculumGenerationService curriculumGenerationService;
    private final CurriculumService curriculumService;
    private final CurriculumHandoffService curriculumHandoffService;
    private final CurriculumTutoringLinkService curriculumTutoringLinkService;

    @Operation(summary = "커리큘럼 초안 받기 · 다시 만들기",
            description = "상담 학생 정보로 커리큘럼을 만든다(최대 약 25초 동기 호출). 처음 성공할 때만 이용권을 쓰고(만료가 가까운 것부터), "
                    + "같은 학생 다시 만들기는 차감하지 않으며 고친 내용은 사라진다. "
                    + "이용권 없음 CURRICULUM402_1(결제 화면) · 입금 확인 중 402_2(토스트) · 생성 중 409_1 · 과외로 만든 뒤 409_2 · "
                    + "AI 실패 AI503_1(이용권 차감 없음, [다시 시도]).")
    @PostMapping("/api/v1/consult-students/{consultStudentId}/curriculum")
    public ApiResponse<CurriculumResponse> generate(@AuthenticationPrincipal CustomOAuth2User principal,
                                                    @PathVariable Long consultStudentId) {
        return ApiResponse.onSuccess(CurriculumSuccessCode.GENERATED,
                curriculumGenerationService.generate(principal.getUserId(), consultStudentId));
    }

    @Operation(summary = "커리큘럼 보기",
            description = "T-27 커리큘럼 초안 · 학생 상세에서 열기. readOnly=true(과외로 만듦)면 제목 '커리큘럼', "
                    + "[다시 만들기] · [이 커리큘럼으로 과외 만들기] 대신 [학부모님께 수업 계획서 다시 보내기].")
    @GetMapping("/api/v1/curricula/{curriculumId}")
    public ApiResponse<CurriculumResponse> get(@AuthenticationPrincipal CustomOAuth2User principal,
                                               @PathVariable Long curriculumId) {
        return ApiResponse.onSuccess(CurriculumSuccessCode.FOUND,
                curriculumService.get(principal.getUserId(), curriculumId));
    }

    @Operation(summary = "커리큘럼 고치기",
            description = "주교재 칩 선택 · 기간별 계획 [고치기] → [완료]. 보낸 것만 바꾸고, 단계 내용이 비면 이전 내용을 둔다. "
                    + "과외를 만든 뒤에도 고칠 수 있다. 이 커리큘럼에 없는 교재 · 단계면 CURRICULUM400_1.")
    @PatchMapping("/api/v1/curricula/{curriculumId}")
    public ApiResponse<CurriculumResponse> edit(@AuthenticationPrincipal CustomOAuth2User principal,
                                                @PathVariable Long curriculumId,
                                                @Valid @RequestBody CurriculumEditRequest request) {
        return ApiResponse.onSuccess(CurriculumSuccessCode.EDITED,
                curriculumService.edit(principal.getUserId(), curriculumId, request));
    }

    @Operation(summary = "이 커리큘럼으로 과외 만들기",
            description = "준비 카드 ③을 완료로 남기고(처음 한 번), 과외 만들기 1~4단계에 미리 채울 값을 POST /tutorings 요청 모양으로 준다. "
                    + "여러 번 불러도 같은 값이다(중간에 나갔다가 준비 카드 ④에서 다시 시작). 저장할 때 curriculumId를 함께 보내면 연결된다. "
                    + "이미 과외로 만듦 CURRICULUM409_3 · 생성 중 409_1 · 수업 중인 과외용 409_5 · 없음 404_1.")
    @PostMapping("/api/v1/curricula/{curriculumId}/handoff")
    public ApiResponse<CurriculumHandoffResponse> handOff(@AuthenticationPrincipal CustomOAuth2User principal,
                                                          @PathVariable Long curriculumId) {
        return ApiResponse.onSuccess(CurriculumSuccessCode.HANDED_OFF,
                curriculumHandoffService.handOff(principal.getUserId(), curriculumId));
    }

    @Operation(summary = "커리큘럼을 기존 과외에 연결",
            description = "이미 과외 중인 학생용으로 받은 커리큘럼(targetTutoringId 있음)을 선생님이 확인한 뒤 그 과외에 연결한다. "
                    + "연결하면 학부모 링크에 수업 계획서가 보이고 다시 만들 수 없다. 연결할 수업 중 과외 없음 CURRICULUM404_2 · "
                    + "이미 연결한 커리큘럼 409_3 · 그 과외에 다른 커리큘럼이 있음 409_4 · 생성 중 409_1.")
    @PostMapping("/api/v1/curricula/{curriculumId}/tutoring-link")
    public ApiResponse<CurriculumResponse> linkTutoring(@AuthenticationPrincipal CustomOAuth2User principal,
                                                        @PathVariable Long curriculumId) {
        return ApiResponse.onSuccess(CurriculumSuccessCode.TUTORING_LINKED,
                curriculumTutoringLinkService.link(principal.getUserId(), curriculumId));
    }
}
