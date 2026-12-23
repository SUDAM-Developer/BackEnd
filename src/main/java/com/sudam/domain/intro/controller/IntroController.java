package com.sudam.domain.intro.controller;

import com.sudam.domain.intro.dto.request.IntroDraftRequest;
import com.sudam.domain.intro.dto.request.IntroInputRequest;
import com.sudam.domain.intro.dto.request.IntroLengthRequest;
import com.sudam.domain.intro.dto.request.IntroSectionEditRequest;
import com.sudam.domain.intro.dto.response.IntroResponse;
import com.sudam.domain.intro.enums.IntroSectionKey;
import com.sudam.domain.intro.exception.code.IntroSuccessCode;
import com.sudam.domain.intro.service.IntroGenerationService;
import com.sudam.domain.intro.service.IntroService;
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
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "소개서", description = "첫 과외 소개서 입력 · AI 생성 · 조회 · 고치기 · 복사 API")
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/intros/me")
public class IntroController {

    private final IntroService introService;
    private final IntroGenerationService introGenerationService;

    @Operation(summary = "소개서 입력 저장",
            description = "T-24 입력값을 저장한다(덮어쓰기). [무료 진단 받기]는 이 저장 뒤에 생성을 부른다. "
                    + "만든 칸은 다시 만들기 전까지 그대로다. 저장하면 임시 저장(draft)은 지워진다. 생성 중이면 INTRO409_1.")
    @PutMapping
    public ApiResponse<IntroResponse> saveInputs(@AuthenticationPrincipal CustomOAuth2User principal,
                                                 @Valid @RequestBody IntroInputRequest request) {
        return ApiResponse.onSuccess(IntroSuccessCode.INPUTS_SAVED,
                introService.saveInputs(principal.getUserId(), request));
    }

    @Operation(summary = "소개서 입력 임시 저장",
            description = "T-24에서 쓰다 만 값을 저장한다(덮어쓰기). 모든 칸이 선택이고 기타 내용이 비어 있어도 된다. "
                    + "조회 응답의 draft로 돌려준다. 저장한 입력(inputs)과 만든 칸은 바꾸지 않는다. 생성 중이면 INTRO409_1.")
    @PutMapping("/draft")
    public ApiResponse<IntroResponse> saveDraft(@AuthenticationPrincipal CustomOAuth2User principal,
                                                @Valid @RequestBody IntroDraftRequest request) {
        return ApiResponse.onSuccess(IntroSuccessCode.DRAFT_SAVED,
                introService.saveDraft(principal.getUserId(), request));
    }

    @Operation(summary = "소개서 AI 생성 (진단 · 다시 만들기)",
            description = "[무료 진단 받기] · [다시 만들기] · [다시 시도]. PUT으로 저장한 입력으로 8칸을 새로 만든다(고친 내용은 사라짐). "
                    + "최대 약 25초 걸리는 동기 호출이다. 응답은 GET과 같은 모양이고 aiStatus=DONE. "
                    + "입력이 없으면 INTRO404_1, 이미 생성 중이면 INTRO409_1, "
                    + "AI 실패 · 20초 초과면 AI503_1(aiStatus=FAILED, 입력과 이전 칸은 그대로).")
    @PostMapping("/generation")
    public ApiResponse<IntroResponse> generate(@AuthenticationPrincipal CustomOAuth2User principal) {
        return ApiResponse.onSuccess(IntroSuccessCode.GENERATED, introGenerationService.generate(principal.getUserId()));
    }

    @Operation(summary = "소개서 조회",
            description = "status로 화면을 고른다: NONE 입력(T-24) / DIAGNOSED · PENDING 진단 미리보기(T-30) / UNLOCKED 전문(T-25). "
                    + "작성 중인 입력이 있으면 draft에 담긴다. 결제 승인 전에는 관리 방식 칸만 body가 있고 나머지는 null(isLocked=true).")
    @GetMapping
    public ApiResponse<IntroResponse> get(@AuthenticationPrincipal CustomOAuth2User principal) {
        return ApiResponse.onSuccess(IntroSuccessCode.INTRO_FOUND, introService.get(principal.getUserId()));
    }

    @Operation(summary = "소개서 칸 고치기",
            description = "T-25 [직접 수정] → [완료]. 'AI 초안' 배지가 사라진다. 결제 승인 전이면 INTRO403_1.")
    @PatchMapping("/sections/{sectionKey}")
    public ApiResponse<IntroResponse> editSection(@AuthenticationPrincipal CustomOAuth2User principal,
                                                  @PathVariable IntroSectionKey sectionKey,
                                                  @Valid @RequestBody IntroSectionEditRequest request) {
        return ApiResponse.onSuccess(IntroSuccessCode.SECTION_EDITED,
                introService.editSection(principal.getUserId(), sectionKey, request.body()));
    }

    @Operation(summary = "소개서 길이 바꾸기", description = "짧게 · 핵심 5칸(SHORT) / 보통 · 8칸 모두(NORMAL).")
    @PatchMapping("/length")
    public ApiResponse<IntroResponse> changeLength(@AuthenticationPrincipal CustomOAuth2User principal,
                                                   @Valid @RequestBody IntroLengthRequest request) {
        return ApiResponse.onSuccess(IntroSuccessCode.LENGTH_CHANGED,
                introService.changeLength(principal.getUserId(), request.lengthMode()));
    }

    @Operation(summary = "소개서 복사 기록",
            description = "[복사하기]를 누른 시각을 남긴다. 복사할 글은 프론트가 보이는 칸을 '[칸 이름]\\n본문'으로 묶어 만든다.")
    @PostMapping("/copies")
    public ApiResponse<IntroResponse> copy(@AuthenticationPrincipal CustomOAuth2User principal) {
        return ApiResponse.onSuccess(IntroSuccessCode.COPIED, introService.markCopied(principal.getUserId()));
    }
}
