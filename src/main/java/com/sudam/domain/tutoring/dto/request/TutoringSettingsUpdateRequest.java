package com.sudam.domain.tutoring.dto.request;

import com.sudam.domain.tutoring.enums.ParentUpdateFrequency;
import jakarta.validation.constraints.AssertTrue;

/**
 * 공유 설정 카드 (7.2.2). 보낸 키만 바꾼다. 근황 빈도는 다음 기록부터, 숙제 · 미입금 알림은 바로 적용된다.
 */
public record TutoringSettingsUpdateRequest(
        ParentUpdateFrequency parentUpdateFrequency,
        Boolean homeworkNotifyEnabled,
        Boolean unpaidReminderEnabled
) {

    @AssertTrue(message = "바꿀 설정을 하나 이상 보내 주세요.")
    public boolean isAnyField() {
        return parentUpdateFrequency != null || homeworkNotifyEnabled != null || unpaidReminderEnabled != null;
    }
}
