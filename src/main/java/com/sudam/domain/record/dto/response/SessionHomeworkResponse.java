package com.sudam.domain.record.dto.response;

import lombok.Builder;

import java.time.LocalDate;
import java.util.List;

// [다음 숙제] 링크 화면 (12/24 디자인 '숙제 안내 링크'). 학부모 · 학생 공용이고 이해도는 넣지 않는다.
@Builder
public record SessionHomeworkResponse(
        String teacherName,      // 선생님 이름 ('9월 30일 (수) 수업 · 한서윤 선생님')
        LocalDate date,          // 수업 날짜
        List<String> textbooks,  // 그 회차 진도에 들어간 교재 이름 (교재 ID 순). [안 함] 교재는 없다
        String nextHomework      // 다음 숙제. 카톡을 보낸 뒤 기록에서 숙제를 지웠으면 null
) {
}
