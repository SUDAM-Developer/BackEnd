package com.sudam.domain.curriculum.dto.response;

import com.sudam.domain.tutoring.dto.request.TutoringCreateRequest;
import com.sudam.domain.tutoring.dto.response.LastAccountResponse;

import java.util.List;

/**
 * [이 커리큘럼으로 과외 만들기] (11.4.3) 과외 만들기 1~4단계에 미리 채울 값. 모두 고칠 수 있다.
 * 모양은 {@code POST /api/v1/tutorings} 요청과 같아서, 프론트는 고친 값에 {@code curriculumId}를 붙여 그대로 보내면 된다.
 *
 * @param student    학생 이름 · 지금 학년 · 과목
 * @param textbooks  고른 주교재 + 부교재 (진도 단위 Unit/단원, 시작 1)
 * @param schedules  제안 요일 × 18:00–19:30 (요일 1 월 ~ 7 일)
 * @param policy     정산 회차 · 선불 · 수업료 예시 (정산 회차 × 회당 단가)
 * @param account    지난 과외 입금 계좌 (2.2.4). 첫 과외면 null
 */
public record CurriculumHandoffResponse(
        Long curriculumId,
        Long consultStudentId,
        TutoringCreateRequest.Student student,
        List<TutoringCreateRequest.TextbookItem> textbooks,
        List<TutoringCreateRequest.ScheduleItem> schedules,
        TutoringCreateRequest.Policy policy,
        LastAccountResponse.Account account
) {
}
