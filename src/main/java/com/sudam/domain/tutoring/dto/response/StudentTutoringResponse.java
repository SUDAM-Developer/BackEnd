package com.sudam.domain.tutoring.dto.response;

import com.sudam.domain.tutoring.enums.TutoringStatus;
import lombok.Builder;

import java.util.List;

// 학생 링크로 여는 과외 화면 (#167). 금액 · 계좌 · 연락처 · 정산 정보 · 수업 계획서는 넣지 않는다.
@Builder
public record StudentTutoringResponse(
        TutoringStatus tutoringStatus, // ACTIVE / ENDED. 종료 과외도 링크 만료(종료 + 30일) 전까지 열린다
        ParentTutoringResponse.Header header, // 선생님 이름 · 과목 · 학생 이름 (학부모 링크와 같은 형식)
        List<ParentTutoringResponse.Upcoming> upcoming // 다가오는 수업 0~1건 + 공유 일정. 날짜 순, 없으면 빈 배열
) {
}
