package com.sudam.domain.curriculum.service;

import com.sudam.global.reference.ReferenceCsv;
import com.sudam.global.util.PrivacyMask;

import java.util.List;
import java.util.stream.Collectors;

/**
 * 커리큘럼 생성 프롬프트 (11.4.1). 숫자(주 범위 · 회차)는 규칙으로 정해 알려 주고, AI는 단계 이름 · 내용 · 교재만 쓴다.
 * 학생 이름 · 선생님 이름은 보내지 않는다. 상담 메모는 학생 이름을 '학생'으로, 연락처를 *** 로 가려 보낸다 (사용자 결정 12-16).
 * 목표별 기본 틀 · 교재 기본표 · 사례 DB 교재 후보(허용 목록)와, 같은 과목 · 학년 사례 3건을 '참고 사례'(목표 · 단계 · 교재 이름 ·
 * 1회 수업 구성)로 붙인다 ({@link CurriculumReferenceCatalog}). 규칙은 기획 'AI 프롬프트 기준'을 따른다.
 */
public final class CurriculumPrompt {

    private static final int REFERENCE_FIELD_MAX = 160;
    private static final char NEW_LINE = '\n';

    private CurriculumPrompt() {
    }

    /***
     * 함수 기능: 역할 · 규칙 · 출력 JSON 모양을 담은 system 프롬프트 (기획 'AI 프롬프트 기준').
     *          JSON 모드라 'JSON'이라는 단어가 들어 있어야 한다.
     * @param stageCount 단계 수 (보통 4)
     */
    public static String system(int stageCount) {
        return """
                당신은 과외 선생님이 상담 직후 학부모에게 보여 줄 커리큘럼 초안을 짜 주는 교육 전문가입니다.
                서버가 정한 값에 맞춰 단계마다 이름 · 내용 · 교재 진도를 쓰고, 교재를 고릅니다.

                서버가 정한 값 (바꾸지 않음):
                - 목표 줄 · 기간 · 주 횟수 · 한 번 90분 · 총 회차 · 요일 · 정산 · 단계 수와 단계별 기간 · 1회 수업 구성 · 메모 반영 문구는 서버 값입니다.
                - 단계는 정확히 %d개, 주어진 순서와 기간 그대로 씁니다. 숫자를 바꾸거나 새로 만들지 않습니다.

                쓰는 값:
                - name: 단계 이름, 15자 이내 (예: 진단과 개념).
                - content: 문장이 아니라 명사형 짧은 구를 쉼표로 이은 한 줄, 60자 이내 (예: 진단 테스트로 약한 단원 찾기, 시험 범위 개념 정리). 쉼표 뒤는 한 칸 띄웁니다.
                - progressText: 추천한 교재와 진도 범위, 30자 이내. 영어는 Unit 단위(예: 리딩튜터 Unit 1~4), 그 밖의 과목은 단원 단위(예: 쎈 중2 1~3단원). 모르면 빈 문자열.
                - mainTextbooks: 주교재 후보 2개, subTextbook: 부교재 1권. 각 20자 이내.
                - 교재는 user의 '교재 후보'(사례 DB에서 많이 쓰인 순)와 '교재 기본표' 안에서만, 이 학생의 과목 · 학년에 맞는 것을 고릅니다. 목록에 없는 교재 이름은 지어내지 않습니다.
                - 단계 내용 · 진도에 나오는 교재 이름은 추천한 교재만 씁니다.

                지어내지 않기:
                - 상담 메모가 있으면 그 고민을 단계 내용에 반영합니다. 메모에 없는 사실(성적 · 학원 · 시험 날짜)은 지어내지 않습니다.
                - '참고 사례'는 같은 과목 · 학년 인기 선생님 커리큘럼 요약입니다. 단계 나누는 법 · 1회 수업 구성 · 교재 고르는 법만 참고하고, 사례 문장 · 목표 · 성적 · 기간을 이 학생의 것처럼 쓰지 않습니다.
                - 학생 이름, 연락처, 링크, 다른 서비스나 플랫폼 이름(김과외 · 숨고 · 당근 등), 이모지는 쓰지 않습니다.
                - 영어가 아닌 과목에는 '지문' · 'UNIT' 같은 영어 수업 용어를 쓰지 않습니다.

                출력은 JSON 하나만 냅니다. 모양:
                {"stages": [{"name": "...", "content": "...", "progressText": "..."}], "mainTextbooks": ["...", "..."], "subTextbook": "..."}
                """.formatted(stageCount);
    }

    /***
     * 함수 기능: 학생 정보(이름 제외) · 단계별 기간과 기본 틀 · 교재 기본표 · 가린 상담 메모로 user 프롬프트를 만든다 (사례 없음).
     */
    public static String user(CurriculumInput input, CurriculumPlan plan) {
        return user(input, plan, List.of(), List.of(), List.of());
    }

    /***
     * 함수 기능: user 프롬프트에 교재 후보 · 참고 사례 · (다시 만들 때) 앞 초안의 문제를 붙인다.
     * @param references         {@link CurriculumReferenceCatalog}가 고른 같은 과목 · 학년 사례 (비면 붙이지 않음)
     * @param textbookCandidates 사례 DB에서 많이 쓰인 과목 교재 (비면 교재 기본표만)
     * @param problems           서버 검사에서 걸린 문제 (첫 생성이면 빈 목록)
     */
    public static String user(CurriculumInput input, CurriculumPlan plan, List<CurriculumReference> references,
                              List<String> textbookCandidates, List<String> problems) {
        String stages = plan.stages().stream()
                .map(stage -> "%d단계 (%s, %d주): 기본 틀 '%s' — %s".formatted(stage.sortOrder(), stage.periodLabel(),
                        stage.weeks(), stage.name(), stage.content()))
                .collect(Collectors.joining("\n"));
        String lesson = plan.lessonStructure().stream()
                .map(part -> part.part() + " " + part.minutes() + "분")
                .collect(Collectors.joining(" · "));
        String memo = input.consultMemo() == null || input.consultMemo().isBlank()
                ? "없음"
                : PrivacyMask.contactsAndName(input.consultMemo().strip(), input.studentName(), "학생");
        String exam = input.upcomingExam() == null || input.upcomingExam().isBlank()
                ? "없음" : PrivacyMask.contacts(input.upcomingExam().strip());
        String candidates = textbookCandidates.isEmpty() ? "없음 (교재 기본표에서 고름)"
                : String.join(", ", textbookCandidates);
        return """
                학년: %s
                과목: %s
                지금 성적: %s
                목표: %s
                다가오는 시험: %s
                기간: 총 %d주 · 주 %d회 · 한 번 %d분 · 모두 %d회
                1회 수업 구성: %s

                단계별 기간과 기본 틀 (기간은 그대로, 이름 · 내용은 학생에 맞게 다듬어도 됨):
                %s

                교재 기본표: 주교재 %s / 부교재 %s
                교재 후보 (사례 DB에서 많이 쓰인 순): %s
                상담 메모: %s
                """.formatted(
                PrivacyMask.contacts(input.gradeLabel()),
                PrivacyMask.contacts(input.subjectName()),
                PrivacyMask.contacts(input.levelLabel()),
                PrivacyMask.contacts(input.goalLabel()),
                exam,
                plan.totalWeeks(), plan.lessonsPerWeek(), plan.minutesPerLesson(), plan.totalLessons(),
                lesson,
                stages,
                String.join(", ", plan.defaultTextbooks().mainCandidates()), plan.defaultTextbooks().sub(),
                candidates,
                memo) + references(references) + retryNote(problems);
    }

    // 다시 만들 때 앞 초안이 걸린 검사 문제를 알려 준다.
    static String retryNote(List<String> problems) {
        if (problems.isEmpty()) {
            return "";
        }
        return "\n앞 초안이 아래 기준에 맞지 않았습니다. 기준에 맞게 다시 씁니다:\n- " + String.join("\n- ", problems) + "\n";
    }

    // 사례 칸은 원문이 길 수 있어 자른다. 내용이 없는 칸('명시 없음' · '—')은 뺀다.
    static String references(List<CurriculumReference> references) {
        if (references.isEmpty()) {
            return "";
        }
        StringBuilder sb = new StringBuilder("""

                참고 사례 (같은 과목 · 학년 인기 선생님 커리큘럼 요약. 문장을 베끼지 말고 짜임새만 참고):
                """);
        for (int i = 0; i < references.size(); i++) {
            CurriculumReference ref = references.get(i);
            sb.append("사례 ").append(i + 1).append(" (").append(ref.subjectText()).append(" · ")
                    .append(ref.gradeText()).append(")").append(NEW_LINE);
            appendField(sb, "목표", ref.goal());
            appendField(sb, "단계 구성", ref.stages());
            appendField(sb, "사용 교재", ref.textbooks());
            appendField(sb, "1회 수업 구성", ref.lesson());
        }
        return sb.toString();
    }

    private static void appendField(StringBuilder sb, String label, String value) {
        if (ReferenceCsv.isEmptyValue(value)) {
            return;
        }
        String text = PrivacyMask.contacts(value.strip());
        if (text.codePointCount(0, text.length()) > REFERENCE_FIELD_MAX) {
            text = text.substring(0, text.offsetByCodePoints(0, REFERENCE_FIELD_MAX)) + "…";
        }
        sb.append("- ").append(label).append(": ").append(text).append(NEW_LINE);
    }
}
