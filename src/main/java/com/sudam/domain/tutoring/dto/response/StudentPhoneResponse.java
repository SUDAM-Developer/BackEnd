package com.sudam.domain.tutoring.dto.response;

// 학생 번호 추가 · 수정 응답
public record StudentPhoneResponse(
        Long participantId            // 학생 받는 사람 ID. 학생 초대 카톡(POST /shares, INVITE)을 보낼 때 쓴다
) {
}
