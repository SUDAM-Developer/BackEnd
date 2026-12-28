package com.sudam.domain.schedule.dto.request;

import com.sudam.domain.schedule.enums.EventCategory;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;

/**
 * 일정 추가 · 수정 시트 (5.1.3). 수정도 모든 값을 다시 보낸다.
 */
public record TeacherEventRequest(

        @NotNull(message = "종류를 골라 주세요.")
        EventCategory category,

        // '기타'를 골랐을 때 직접 입력한 내용. 안 보내도 되고, 다른 종류면 저장하지 않는다 (#236)
        @Size(max = 20, message = "기타 내용은 20자까지 쓸 수 있어요.")
        String categoryOther,

        // null = '학생 없이'
        Long tutoringId,

        @NotNull(message = "날짜를 골라 주세요.")
        LocalDate date,

        @Size(max = 40, message = "메모는 40자까지 쓸 수 있어요.")
        String memo,

        @NotNull(message = "학부모님 링크에 보일지 골라 주세요.")
        Boolean shareWithParent
) {

    @AssertTrue(message = "학생을 고른 일정만 학부모님 링크에 보일 수 있어요.")
    public boolean isShareTargetValid() {
        return !Boolean.TRUE.equals(shareWithParent) || tutoringId != null;
    }

    // 종류가 '기타'가 아니면 버린다.
    public String normalizedCategoryOther() {
        return category == EventCategory.ETC ? blankToNull(categoryOther) : null;
    }

    public String normalizedMemo() {
        return blankToNull(memo);
    }

    // 공백만 쓴 값은 쓰지 않은 것으로 본다.
    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }
}
