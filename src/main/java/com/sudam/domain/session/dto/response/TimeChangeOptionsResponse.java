package com.sudam.domain.session.dto.response;

import com.fasterxml.jackson.annotation.JsonFormat;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

/**
 * 수업 시간 바꾸기 시트의 시간 칩 (T-35).
 *
 * @param startTime         지금 시작 시각 ('지금 18:00 시작이에요')
 * @param options           고를 수 있는 시작 시각 ("HH:mm"). 09:00~22:00 30분 단위에서 지금 시각, 같은 날 다른 수업과 겹치는 시각,
 *                          오늘이면 지난 시각을 뺐다
 * @param hasAcceptedParent 초대를 수락한 학부모가 있는지. 없으면 시트 대신 '학부모님이 초대를 수락하면 보낼 수 있어요'
 */
public record TimeChangeOptionsResponse(
        LocalDate date,
        @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "HH:mm") LocalTime startTime,
        @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "HH:mm") LocalTime endTime,
        List<String> options,
        boolean hasAcceptedParent
) {
}
