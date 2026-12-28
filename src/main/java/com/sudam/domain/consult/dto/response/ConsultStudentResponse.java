package com.sudam.domain.consult.dto.response;

import com.sudam.domain.user.enums.Subject;

import java.time.LocalDateTime;
import java.util.List;

/**
 * T-26 '학생 정보'를 다시 열 때 칩 선택과 입력칸을 그대로 채우는 값 (11.3.1).
 *
 * @param gradeLabel     오늘 기준 학년 라벨 (고1 · 졸업, 기타면 입력값)
 * @param subjectName    과목 표시 이름 (기타면 입력값)
 * @param goals          목표 (고른 순서, 1개 이상)
 * @param goal           첫 번째 목표. 여러 개 고르기(#231) 전 화면용이고 프론트가 goals로 옮기면 지운다
 * @param periodWeeks    계산용 주 수 (기타는 숫자를 읽어 계산, 못 읽으면 12)
 * @param lessonsPerWeek 계산용 주 n회 (기타는 숫자를 읽음, 못 읽으면 2)
 * @param consultMemo    상담 메모 (학부모 · 학생에게 공유하지 않음)
 * @param curriculumId   받은 커리큘럼. 커리큘럼 작업 전까지 항상 null
 * @param tutoringId     과외로 만들었으면 값
 * @param targetTutoringId 이미 과외 중인 학생용이면 그 과외 (수업 중일 때만). 아니면 null
 * @param readOnly       과외로 만든 뒤면 true
 */
public record ConsultStudentResponse(
        Long consultStudentId,
        String studentName,
        int gradeLevel,
        String gradeOther,
        String gradeLabel,
        Subject subject,
        String subjectOther,
        String subjectName,
        Choice currentLevel,
        List<Choice> goals,
        Choice goal,
        String upcomingExam,
        Choice period,
        Choice frequency,
        int periodWeeks,
        int lessonsPerWeek,
        String consultMemo,
        Long curriculumId,
        Long tutoringId,
        Long targetTutoringId,
        boolean readOnly,
        LocalDateTime createdAt,
        LocalDateTime updatedAt
) {

    // 칩 그룹 하나: 코드, 기타 입력값(칩이면 null), 화면 라벨(기타면 입력값)
    public record Choice(String code, String other, String label) {
    }
}
