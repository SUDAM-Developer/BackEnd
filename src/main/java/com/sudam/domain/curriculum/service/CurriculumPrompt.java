package com.sudam.domain.curriculum.service;

import com.sudam.global.util.PrivacyMask;

import java.util.stream.Collectors;

/**
 * 커리큘럼 생성 프롬프트 (11.4.1). 숫자(주 범위 · 회차)는 규칙으로 정해 알려 주고, AI는 단계 이름 · 내용 · 교재만 쓴다.
 * 학생 이름 · 선생님 이름은 보내지 않는다. 상담 메모는 학생 이름을 '학생'으로, 연락처를 *** 로 가려 보낸다 (사용자 결정 12-16).
 * 인기 선생님 커리큘럼 · 교재 DB는 기획 정리 중이라 목표별 기본 틀과 교재 기본표를 예시로 준다.
 */
public final class CurriculumPrompt {

    private CurriculumPrompt() {
    }

    /***
     * 함수 기능: 역할 · 규칙 · 출력 JSON 모양을 담은 system 프롬프트. JSON 모드라 'JSON'이라는 단어가 들어 있어야 한다.
     * @param stageCount 단계 수 (보통 4)
     */
    public static String system(int stageCount) {
        return """
                당신은 과외 선생님이 상담 직후 학부모에게 보여 줄 커리큘럼 초안을 짜 주는 교육 전문가입니다.
                학생 정보와 정해진 단계별 기간에 맞춰, 단계마다 이름 · 내용 · 교재 진도를 씁니다.

                규칙:
                - 단계는 정확히 %d개, 주어진 순서와 기간 그대로 씁니다. 기간 · 횟수 같은 숫자는 바꾸지 않습니다.
                - name: 단계 이름, 15자 이내 (예: 진단과 개념).
                - content: 그 기간에 할 일, 쉼표로 이은 한 줄 60자 이내 (예: 진단 테스트로 약한 단원 찾기, 시험 범위 개념 정리).
                - progressText: 교재와 진도 범위, 30자 이내 (예: 쎈 중2 1~3단원). 모르면 빈 문자열.
                - mainTextbooks: 이 학생에게 맞는 실제로 많이 쓰는 주교재 2개, 각 20자 이내. subTextbook: 부교재 1개.
                - 상담 메모가 있으면 그 고민을 단계 내용에 반영합니다. 메모에 없는 사실(성적 · 학원 · 시험 날짜)은 지어내지 않습니다.
                - 학생 이름, 연락처, 링크, 다른 서비스 이름, 이모지는 쓰지 않습니다. 존댓말 명사형으로 짧게 씁니다.

                출력은 JSON 하나만 냅니다. 모양:
                {"stages": [{"name": "...", "content": "...", "progressText": "..."}], "mainTextbooks": ["...", "..."], "subTextbook": "..."}
                """.formatted(stageCount);
    }

    /***
     * 함수 기능: 학생 정보(이름 제외) · 단계별 기간과 기본 틀 · 교재 예시 · 가린 상담 메모로 user 프롬프트를 만든다.
     */
    public static String user(CurriculumInput input, CurriculumPlan plan) {
        String stages = plan.stages().stream()
                .map(stage -> "%d단계 (%s, %d주): 기본 틀 '%s' — %s".formatted(stage.sortOrder(), stage.periodLabel(),
                        stage.weeks(), stage.name(), stage.content()))
                .collect(Collectors.joining("\n"));
        String memo = input.consultMemo() == null || input.consultMemo().isBlank()
                ? "없음"
                : PrivacyMask.contactsAndName(input.consultMemo().strip(), input.studentName(), "학생");
        String exam = input.upcomingExam() == null || input.upcomingExam().isBlank()
                ? "없음" : PrivacyMask.contacts(input.upcomingExam().strip());
        return """
                학년: %s
                과목: %s
                지금 성적: %s
                목표: %s
                다가오는 시험: %s
                기간: 총 %d주 · 주 %d회 · 한 번 %d분 · 모두 %d회

                단계별 기간과 기본 틀 (기간은 그대로, 이름 · 내용은 학생에 맞게 다듬어도 됨):
                %s

                교재 예시: 주교재 %s / 부교재 %s
                상담 메모: %s
                """.formatted(
                PrivacyMask.contacts(input.gradeLabel()),
                PrivacyMask.contacts(input.subjectName()),
                PrivacyMask.contacts(input.levelLabel()),
                PrivacyMask.contacts(input.goalLabel()),
                exam,
                plan.totalWeeks(), plan.lessonsPerWeek(), plan.minutesPerLesson(), plan.totalLessons(),
                stages,
                String.join(", ", plan.defaultTextbooks().mainCandidates()), plan.defaultTextbooks().sub(),
                memo);
    }
}
