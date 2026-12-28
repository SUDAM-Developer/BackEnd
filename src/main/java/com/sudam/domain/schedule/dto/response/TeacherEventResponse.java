package com.sudam.domain.schedule.dto.response;

import com.sudam.domain.schedule.entity.TeacherEvent;
import com.sudam.domain.schedule.enums.EventCategory;

import java.time.LocalDate;

/**
 * 선생님 일정 하나 (일정 탭 '일정' 카드, 5.1.3). 카드 제목은 categoryName + studentName, 시각은 '종일'.
 *
 * @param categoryOther '기타' 직접 입력. 다른 종류이거나 쓰지 않았으면 null
 * @param categoryName  종류 표시 이름 ('학교 시험'). '기타'에 직접 입력한 내용이 있으면 그 내용
 * @param tutoringId    '학생 없이'면 null
 * @param memo          선생님만 보는 메모. 없으면 null
 */
public record TeacherEventResponse(
        Long eventId,
        EventCategory category,
        String categoryOther,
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
                event.getCategoryOther(),
                event.getCategoryOther() == null ? event.getCategory().getDisplayName() : event.getCategoryOther(),
                event.getTutoring() == null ? null : event.getTutoring().getId(),
                event.getTutoring() == null ? null : event.getTutoring().getStudentName(),
                event.getEventDate(),
                event.getMemo(),
                event.isShareWithParent());
    }
}
