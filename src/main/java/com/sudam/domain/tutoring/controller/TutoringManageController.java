package com.sudam.domain.tutoring.controller;

import com.sudam.domain.tutoring.dto.request.ParentPhoneRequest;
import com.sudam.domain.tutoring.dto.request.StudentPhoneRequest;
import com.sudam.domain.tutoring.dto.request.TutoringCreateRequest;
import com.sudam.domain.tutoring.dto.response.StudentPhoneResponse;
import com.sudam.domain.tutoring.dto.response.TextbookAddResponse;
import com.sudam.domain.tutoring.exception.code.TutoringSuccessCode;
import com.sudam.domain.tutoring.service.TextbookService;
import com.sudam.domain.tutoring.service.TutoringParticipantService;
import com.sudam.global.ApiResponse;
import com.sudam.global.security.oauth2.CustomOAuth2User;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "과외", description = "과외 생성 · 조회 API")
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/tutorings/{tutoringId}")
public class TutoringManageController {

    private final TextbookService textbookService;
    private final TutoringParticipantService tutoringParticipantService;

    @Operation(summary = "교재 추가",
            description = "과외를 만든 뒤 교재를 한 권 추가한다 (과외당 5권까지). 검증은 과외 만들기 교재 항목과 같다. "
                    + "5권이면 TUTORING409_5, CUSTOM인데 단위 이름이 없으면 TUTORING400_5, 종료 과외는 TUTORING409_2.")
    @PostMapping("/textbooks")
    public ResponseEntity<ApiResponse<TextbookAddResponse>> addTextbook(
            @AuthenticationPrincipal CustomOAuth2User principal,
            @PathVariable Long tutoringId,
            @Valid @RequestBody TutoringCreateRequest.TextbookItem request) {
        TextbookAddResponse response = textbookService.add(principal.getUserId(), tutoringId, request);
        return ResponseEntity
                .status(TutoringSuccessCode.TEXTBOOK_ADDED.getStatus())
                .body(ApiResponse.onSuccess(TutoringSuccessCode.TEXTBOOK_ADDED, response));
    }

    @Operation(summary = "받는 사람 링크 끄기",
            description = "학생 상세 '받는 사람'의 링크를 끈다. 끈 링크는 열리지 않고(PARTICIPANT404_1) 그 사람에게는 카톡을 만들 수 없다. "
                    + "학생 상세 receiveStatus는 LINK_REVOKED. 이 과외의 받는 사람이 아니면 TUTORING404_4.")
    @DeleteMapping("/participants/{participantId}/link")
    public ApiResponse<Void> revokeLink(@AuthenticationPrincipal CustomOAuth2User principal,
                                        @PathVariable Long tutoringId,
                                        @PathVariable Long participantId) {
        tutoringParticipantService.revokeLink(principal.getUserId(), tutoringId, participantId);
        return ApiResponse.onSuccess(TutoringSuccessCode.LINK_REVOKED);
    }

    @Operation(summary = "받는 사람 링크 다시 발급",
            description = "끈 링크('링크 끔', LINK_REVOKED)를 새 링크로 다시 만든다. 예전 링크는 계속 열리지 않고 초대 수락 · 동의 상태는 그대로다. "
                    + "이어서 초대 다시 보내기(POST /shares, INVITE_RESEND)로 보낸다. 링크가 켜져 있으면 TUTORING409_6, "
                    + "종료 과외는 TUTORING409_2, 이 과외의 받는 사람이 아니면 TUTORING404_4.")
    @PostMapping("/participants/{participantId}/link")
    public ResponseEntity<ApiResponse<Void>> reissueLink(@AuthenticationPrincipal CustomOAuth2User principal,
                                                         @PathVariable Long tutoringId,
                                                         @PathVariable Long participantId) {
        tutoringParticipantService.reissueLink(principal.getUserId(), tutoringId, participantId);
        return ResponseEntity
                .status(TutoringSuccessCode.LINK_REISSUED.getStatus())
                .body(ApiResponse.onSuccess(TutoringSuccessCode.LINK_REISSUED));
    }

    @Operation(summary = "학부모 번호 수정",
            description = "학부모 받는 사람의 번호를 바꾼다. 링크 · 초대 수락 상태는 그대로다. "
                    + "이 과외의 학부모가 아니면 TUTORING404_4, 다른 받는 사람 번호와 같으면 TUTORING400_3, 종료 과외는 TUTORING409_2.")
    @PutMapping("/participants/{participantId}/phone")
    public ApiResponse<Void> changeParentPhone(@AuthenticationPrincipal CustomOAuth2User principal,
                                               @PathVariable Long tutoringId,
                                               @PathVariable Long participantId,
                                               @Valid @RequestBody ParentPhoneRequest request) {
        tutoringParticipantService.changeParentPhone(principal.getUserId(), tutoringId, participantId,
                request.normalizedPhone());
        return ApiResponse.onSuccess(TutoringSuccessCode.PARENT_PHONE_SAVED);
    }

    @Operation(summary = "학생 번호 추가 · 수정",
            description = "학생 받는 사람이 없으면 만들고 링크를 발급한다(이어서 학생 초대 카톡을 보낼 수 있다). 있으면 번호만 바꾼다. "
                    + "학부모 번호와 같으면 TUTORING400_3, 종료 과외는 TUTORING409_2.")
    @PutMapping("/student-phone")
    public ApiResponse<StudentPhoneResponse> saveStudentPhone(@AuthenticationPrincipal CustomOAuth2User principal,
                                                              @PathVariable Long tutoringId,
                                                              @Valid @RequestBody StudentPhoneRequest request) {
        return ApiResponse.onSuccess(TutoringSuccessCode.STUDENT_PHONE_SAVED,
                tutoringParticipantService.saveStudentPhone(principal.getUserId(), tutoringId,
                        request.normalizedPhone()));
    }
}
