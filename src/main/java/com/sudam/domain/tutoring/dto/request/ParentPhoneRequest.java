package com.sudam.domain.tutoring.dto.request;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

// 학부모 번호 수정 요청 (학생 상세 '받는 사람')
public record ParentPhoneRequest(
        @NotNull(message = "학부모 번호를 입력해 주세요.")
        @Pattern(regexp = "^010-?\\d{4}-?\\d{4}$", message = "학부모 번호를 확인해 주세요.")
        String phone                  // 학부모 번호 (하이픈은 지우고 저장)
) {

    public String normalizedPhone() {
        return phone.replace("-", "");
    }
}
