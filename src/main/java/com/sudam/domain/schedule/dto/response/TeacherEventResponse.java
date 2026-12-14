package com.sudam.domain.schedule.dto.response;

import com.sudam.domain.schedule.entity.TeacherEvent;
import com.sudam.domain.schedule.enums.EventCategory;

import java.time.LocalDate;

/**
 * 선생님 일정 하나 (일정 탭 '일정' 카드, 5.1.3). 카드 제목은 categoryName + studentName, 시각은 '종일'.
 *
 * @param categoryName 종류 표시 이름 ('학교 시험')
 * @param tutoringId   '학생 없이'면 null
 * @param memo         선생님만 보는 메모. 없으면 null
 */
public record TeacherEventResponse(
        Long eventId,
        EventCategory category,
        String categoryName,
        Long tutoringId,
        String studentName,
        LocalDate date,
        String memo,
        boolean shareWithParent
) {

    public static TeacherEventResponse from(TeacherEvent event) {
        return new TeacherEventResponse(
                event.getId(),
                event.getCategory(),
                event.getCategory().getDisplayName(),
                event.getTutoring() == null ? null : event.getTutoring().getId(),
                event.getTutoring() == null ? null : event.getTutoring().getStudentName(),
                event.getEventDate(),
                event.getMemo(),
                event.isShareWithParent());
    }
}
