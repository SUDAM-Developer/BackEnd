package com.sudam.domain.curriculum.service;

import com.sudam.domain.consult.enums.ConsultGoal;
import com.sudam.domain.curriculum.dto.CurriculumSuggestion;
import com.sudam.domain.curriculum.dto.LessonPart;
import com.sudam.domain.tutoring.enums.PaymentTiming;
import com.sudam.domain.tutoring.enums.ProgressUnit;
import com.sudam.domain.user.enums.Subject;
import com.sudam.global.reference.GradeBand;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 커리큘럼 규칙 계산 (11.4.1 '생성 규칙'). 숫자는 AI가 아니라 여기서 정한다. 데모(buildCurr)와 같은 값을 낸다.
 * <ul>
 *   <li>총 회차 = 주 수 × 주 n회, 한 번 90분, 18:00–19:30</li>
 *   <li>정산 = min(8, 주 n회 × 4) · 선불, 수업료 예시 = 정산 × 회당 단가</li>
 *   <li>기간 4단계 17% · 40% · 25% · 나머지</li>
 *   <li>상담 메모 키워드 → 반영 문구 · 한 번 수업 마지막 15분</li>
 * </ul>
 */
public final class CurriculumRule {

    static final int MINUTES_PER_LESSON = 90;
    static final String START_TIME = "18:00";
    static final String END_TIME = "19:30";
    private static final int MAX_SETTLEMENT_LESSONS = 8;
    private static final int STAGE_COUNT = 4;
    private static final double[] STAGE_RATIOS = {0.17, 0.40, 0.25};
    private static final int GOAL_LINE_MAX = 100;
    private static final int TEXTBOOK_NAME_MAX = 20;
    private static final Pattern TARGET_GRADE = Pattern.compile("(\\d)등급");

    private static final Map<Integer, List<String>> DAYS = Map.of(
            1, List.of("수"),
            2, List.of("수", "토"),
            3, List.of("월", "수", "금"),
            4, List.of("월", "화", "수", "목"),
            5, List.of("월", "화", "수", "목", "금"),
            6, List.of("월", "화", "수", "목", "금", "토"),
            7, List.of("월", "화", "수", "목", "금", "토", "일"));

    // 과목별 교재 기본표 (데모 BOOKS). 인기 선생님 교재 DB가 오기 전 AI 예시이자 빈칸 채움용.
    private static final Map<Subject, List<String>> BOOKS = Map.of(
            Subject.MATH, List.of("개념원리", "쎈", "RPM"),
            Subject.ENGLISH, List.of("수능특강 영어", "Grammar Zone 기본", "리딩튜터 기본"),
            Subject.KOREAN, List.of("개념 국어", "비문학 독해", "문학 독해"),
            Subject.SCIENCE, List.of("오투", "완자", "하이탑"));
    // 영어 기본표의 '수능특강'은 고등 교재라 고등학생이 아니면 입문 교재를 쓴다 (초6에 수능특강이 나오던 문제).
    private static final List<String> ENGLISH_BOOKS_BELOW_HIGH = List.of("리딩튜터 입문", "Grammar Zone 입문", "리딩튜터 기본");

    private CurriculumRule() {
    }

    /***
     * 함수 기능: 상담 학생 값으로 커리큘럼 뼈대를 계산한다.
     * @param input 상담 학생 값
     * @param feePerLesson 수업료 예시 회당 단가 (설정값, 45,000원)
     */
    public static CurriculumPlan plan(CurriculumInput input, int feePerLesson) {
        int weeks = input.periodWeeks();
        int perWeek = input.lessonsPerWeek();
        String memo = input.consultMemo() == null ? "" : input.consultMemo();
        CurriculumPlan.Textbooks books = textbooks(input);
        int settlement = Math.min(MAX_SETTLEMENT_LESSONS, perWeek * 4);

        CurriculumSuggestion suggestion = new CurriculumSuggestion(DAYS.getOrDefault(perWeek, DAYS.get(2)),
                START_TIME, END_TIME, settlement, PaymentTiming.PREPAID, settlement * feePerLesson);

        return new CurriculumPlan(
                goalLine(input),
                weeks,
                perWeek,
                MINUTES_PER_LESSON,
                stages(weeks, templates(input, books)),
                lessonStructure(memo),
                suggestion,
                memoReflections(input, memo),
                books,
                input.subject() == Subject.ENGLISH ? ProgressUnit.UNIT : ProgressUnit.SECTION);
    }

    // '중위권 → 12월 기말고사 내신 대비'
    static String goalLine(CurriculumInput input) {
        String exam = blank(input.upcomingExam()) ? "" : input.upcomingExam().strip() + " ";
        return cut(input.levelLabel() + " → " + exam + input.goalLabel(), GOAL_LINE_MAX);
    }

    /***
     * 함수 기능: 단계별 주 범위를 정한다. 앞 세 단계는 max(1, round(T × 비율)), 마지막은 나머지다.
     *          나머지가 1주보다 작으면 가장 긴 앞 단계에서 1주씩 깎는다. 총 4주 미만이면 단계를 주 수만큼(1주씩) 둔다.
     */
    static List<CurriculumPlan.StagePlan> stages(int totalWeeks, List<String[]> templates) {
        int count = Math.min(STAGE_COUNT, totalWeeks);
        int[] lengths = new int[count];
        if (count < STAGE_COUNT) {
            Arrays.fill(lengths, 1);
        } else {
            int used = 0;
            for (int i = 0; i < STAGE_COUNT - 1; i++) {
                lengths[i] = Math.max(1, (int) Math.round(totalWeeks * STAGE_RATIOS[i]));
                used += lengths[i];
            }
            while (totalWeeks - used < 1) {
                int longest = 0;
                for (int i = 1; i < STAGE_COUNT - 1; i++) {
                    if (lengths[i] > lengths[longest]) {
                        longest = i;
                    }
                }
                lengths[longest]--;
                used--;
            }
            lengths[STAGE_COUNT - 1] = totalWeeks - used;
        }

        List<CurriculumPlan.StagePlan> result = new ArrayList<>();
        int start = 1;
        for (int i = 0; i < count; i++) {
            int end = start + lengths[i] - 1;
            String label = start == end ? start + "주" : start + "~" + end + "주";
            // 단계가 4개보다 적으면 마지막 단계는 틀의 마지막(시험 직전 · 마무리)을 쓴다.
            String[] template = templates.get(i == count - 1 ? STAGE_COUNT - 1 : i);
            result.add(new CurriculumPlan.StagePlan(i + 1, start, lengths[i], label, template[0], template[1]));
            start = end + 1;
        }
        return result;
    }

    // 목표별 기본 틀 (단계 이름, 내용). AI가 학생에 맞게 다듬는 예시다.
    static List<String[]> templates(CurriculumInput input, CurriculumPlan.Textbooks books) {
        String main = books.mainCandidates().get(0);
        String sub = books.sub();
        String exam = blank(input.upcomingExam()) ? "시험" : input.upcomingExam().strip();
        return switch (input.goal()) {
            case SCHOOL_EXAM -> List.of(
                    new String[]{"진단과 개념", "진단 테스트로 약한 단원 찾기, 시험 범위 개념 정리"},
                    new String[]{"유형 훈련", sub + " 단원별 유형, 오답 노트"},
                    new String[]{"기출과 서술형", "학교 기출 3개년, 서술형 답안 쓰기"},
                    new String[]{exam + " 직전", "실전 모의 2회, 실수 유형 점검"});
            case SUNEUNG -> List.of(
                    new String[]{"기초 점검", "개념 빈틈 진단과 보충"},
                    new String[]{"유형별 기출", "자주 나오는 유형부터 기출 풀이"},
                    new String[]{"실전 연습", "시간 재고 풀기, 풀이 순서 정하기"},
                    new String[]{"약점 보완", "오답 유형만 다시 풀기"});
            case ADVANCE -> List.of(
                    new String[]{"다음 학기 개념", "교과서 순서대로 개념"},
                    new String[]{"기본 문제", main + " 기본 문제"},
                    new String[]{"응용 문제", sub + " 응용 문제"},
                    new String[]{"정리 테스트", "단원 평가로 마무리"});
            case BASICS -> List.of(
                    new String[]{"이전 학년 복습", "막힌 단원부터 다시"},
                    new String[]{"지금 진도 개념", main + " 개념"},
                    new String[]{"기본 문제 반복", "같은 유형을 3번씩"},
                    new String[]{"자신감 쌓기", "쉬운 문제로 시간 재기"});
            case OTHER -> List.of(
                    new String[]{"진단", "지금 실력과 목표 확인"},
                    new String[]{"기본기", main + "로 개념 다지기"},
                    new String[]{"응용", sub + " 문제 풀이"},
                    new String[]{"마무리", input.goalLabel() + " 점검"});
        };
    }

    /***
     * 함수 기능: 교재 기본표. 영어가 아니면 이름 뒤에 학년을 붙인다 ('쎈 중2'). 표에 없는 과목은 'OO 기본서 / 문제집 / 실전서'.
     *          영어는 고등학생만 '수능특강 영어'로 시작하고, 그 밖에는 입문 교재다.
     *          주교재 후보 = [첫째, 셋째], 부교재 = 둘째 (데모와 같음).
     */
    static CurriculumPlan.Textbooks textbooks(CurriculumInput input) {
        String subjectName = input.subjectName();
        List<String> base = input.subject() == Subject.ENGLISH
                && !GradeBand.parse(input.gradeLabel()).contains(GradeBand.HIGH)
                ? ENGLISH_BOOKS_BELOW_HIGH
                : BOOKS.getOrDefault(input.subject(),
                        List.of(subjectName + " 기본서", subjectName + " 문제집", subjectName + " 실전서"));
        boolean withGrade = input.subject() != Subject.ENGLISH && !blank(input.gradeLabel());
        List<String> named = base.stream()
                .map(name -> cut(withGrade ? name + " " + input.gradeLabel() : name, TEXTBOOK_NAME_MAX))
                .toList();
        return new CurriculumPlan.Textbooks(List.of(named.get(0), named.get(2)), named.get(1));
    }

    // 한 번 수업 구성 (90분). 마지막 15분은 메모에 따라 실수 점검 · 시간 재고 독해 · 정리 · 오답.
    static List<LessonPart> lessonStructure(String memo) {
        String last = memo.contains("실수") ? "실수 점검" : memo.contains("독해") ? "시간 재고 독해" : "정리 · 오답";
        return List.of(new LessonPart("숙제 확인", 10), new LessonPart("개념", 30), new LessonPart("문제 풀이", 35),
                new LessonPart(last, 15));
    }

    /***
     * 함수 기능: 상담 메모 반영 문구 (11.4.1). 키워드는 과목과 상관없이 같지만, 과목 전용 말은 그 과목일 때만 쓴다.
     *          '계산 실수'는 수학이고 메모에 '계산'이 있을 때만 쓰고, 그 밖에는 '실수가 많다고 하셨어요'로 쓴다
     *          (국어 커리큘럼에 '계산 실수'가 나오던 문제).
     */
    static List<String> memoReflections(CurriculumInput input, String memo) {
        List<String> notes = new ArrayList<>();
        if (memo.contains("실수")) {
            String mistake = input.subject() == Subject.MATH && memo.contains("계산") ? "계산 실수" : "실수";
            notes.add(mistake + "가 많다고 하셨어요 → 매 수업 마지막 15분은 실수 유형 점검");
        }
        if (memo.contains("숙제") && memo.contains("많")) {
            notes.add("학원 숙제가 많아 그만뒀다고 하셨어요 → 숙제는 30분 안에 끝나는 양으로");
        }
        if (!blank(input.upcomingExam())) {
            notes.add(input.upcomingExam().strip() + "까지 남은 기간에 맞춰 진도를 거꾸로 짰어요");
        }
        if (memo.contains("독해")) {
            notes.add("장문 독해가 오래 걸린다고 하셨어요 → 매 수업 시간을 재고 지문 읽기");
        }
        Matcher grade = TARGET_GRADE.matcher(memo);
        if (grade.find()) {
            String focus = input.goal() == ConsultGoal.SCHOOL_EXAM ? "기출과 서술형" : "기출 유형";
            notes.add("목표 " + grade.group(1) + "등급 → " + focus + " 비중을 높였어요");
        }
        return notes;
    }

    static String cut(String text, int max) {
        if (text == null) {
            return null;
        }
        String stripped = text.strip();
        return stripped.codePointCount(0, stripped.length()) <= max
                ? stripped
                : stripped.substring(0, stripped.offsetByCodePoints(0, max)).strip();
    }

    private static boolean blank(String text) {
        return text == null || text.isBlank();
    }
}
