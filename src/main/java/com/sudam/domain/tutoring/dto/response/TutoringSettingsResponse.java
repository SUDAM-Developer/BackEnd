package com.sudam.domain.tutoring.dto.response;

import com.sudam.domain.tutoring.entity.TutoringSetting;
import com.sudam.domain.tutoring.enums.ParentUpdateFrequency;
import com.sudam.domain.tutoring.enums.PresetType;

import java.time.LocalDateTime;

/**
 * 공유 설정 (7.2.2). presetType은 처음 판정한 값 그대로다 (설정을 바꿔도 다시 판정하지 않는다).
 */
public record TutoringSettingsResponse(
        ParentUpdateFrequency parentUpdateFrequency,
        boolean homeworkNotifyEnabled,
        boolean unpaidReminderEnabled,
        PresetType presetType,
        LocalDateTime updatedAt
) {

    public static TutoringSettingsResponse from(TutoringSetting setting) {
        return new TutoringSettingsResponse(setting.getParentUpdateFrequency(), setting.isHomeworkNotifyEnabled(),
                setting.isUnpaidReminderEnabled(), setting.getPresetType(), setting.getUpdatedAt());
    }
}
