package com.sudam.domain.tutoring.dto.request;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

// 학생 번호 추가 · 수정 요청 (학생 상세 '받는 사람')
public record StudentPhoneRequest(
        @NotNull(message = "학생 번호를 입력해 주세요.")
        @Pattern(regexp = "^010-?\\d{4}-?\\d{4}$", message = "학생 번호를 확인해 주세요.")
        String phone                  // 학생 번호 (하이픈은 지우고 저장)
) {

    public String normalizedPhone() {
        return phone.replace("-", "");
    }
}
