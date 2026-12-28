package com.sudam.domain.curriculum.service;

import com.sudam.domain.consult.enums.ConsultGoal;
import com.sudam.domain.user.enums.Subject;

/**
 * 생성 시작 때 트랜잭션 안에서 상담 학생에서 복사해 둔 값. AI 호출은 트랜잭션 밖이라 엔티티를 넘기지 않는다.
 * {@code studentName}은 이용권 '사용함 · 학생 이름'과 메모 가림에만 쓰고 AI에는 보내지 않는다.
 *
 * @param gradeLabel  '중2' · 기타 입력
 * @param subjectName '수학' · 기타 입력
 * @param levelLabel  '중위권' · 기타 입력
 * @param goal        먼저 고른 목표. 단계 기본 틀은 이 목표로 정한다
 * @param goalLabel   고른 목표를 모두 이은 글 ('내신 대비 · 수능 대비', 기타는 입력값)
 */
public record CurriculumInput(
        String studentName,
        String gradeLabel,
        Subject subject,
        String subjectName,
        String levelLabel,
        ConsultGoal goal,
        String goalLabel,
        String upcomingExam,
        int periodWeeks,
        int lessonsPerWeek,
        String consultMemo
) {
}
