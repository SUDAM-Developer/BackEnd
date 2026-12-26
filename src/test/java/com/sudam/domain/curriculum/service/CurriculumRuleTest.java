package com.sudam.domain.curriculum.service;

import com.sudam.domain.consult.enums.ConsultGoal;
import com.sudam.domain.curriculum.CurriculumFixtures;
import com.sudam.domain.curriculum.dto.LessonPart;
import com.sudam.domain.tutoring.enums.PaymentTiming;
import com.sudam.domain.tutoring.enums.ProgressUnit;
import com.sudam.domain.user.enums.Subject;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("CurriculumRule 커리큘럼 규칙 계산")
class CurriculumRuleTest {

    private static CurriculumInput input(int weeks, int perWeek, ConsultGoal goal, Subject subject, String memo,
                                         String exam) {
        String subjectName = subject == Subject.ENGLISH ? "영어" : subject == Subject.OTHER ? "코딩" : "수학";
        return new CurriculumInput("박도윤", "중2", subject, subjectName, "중위권", goal, goal.getLabel(), exam, weeks,
                perWeek, memo);
    }

    @Test
    @DisplayName("T-27 예시(3개월 · 주 2회 · 내신)는 화면과 같은 숫자를 낸다")
    void 화면_예시() {
        // when
        CurriculumPlan plan = CurriculumRule.plan(CurriculumFixtures.input(null), 45000);

        // then
        assertThat(plan.goalLine()).isEqualTo("중위권 → 12월 기말고사 내신 대비");
        assertThat(plan.totalLessons()).isEqualTo(24);
        assertThat(plan.minutesPerLesson()).isEqualTo(90);
        assertThat(plan.stages()).extracting(CurriculumPlan.StagePlan::periodLabel)
                .containsExactly("1~2주", "3~7주", "8~10주", "11~12주");
        assertThat(plan.stages()).extracting(CurriculumPlan.StagePlan::name)
                .containsExactly("진단과 개념", "유형 훈련", "기출과 서술형", "12월 기말고사 직전");
        assertThat(plan.suggestion().days()).containsExactly("수", "토");
        assertThat(plan.suggestion().startTime()).isEqualTo("18:00");
        assertThat(plan.suggestion().endTime()).isEqualTo("19:30");
        assertThat(plan.suggestion().settlementLessons()).isEqualTo(8);
        assertThat(plan.suggestion().paymentTiming()).isEqualTo(PaymentTiming.PREPAID);
        assertThat(plan.suggestion().feeExample()).isEqualTo(360000);
        assertThat(plan.lessonStructure()).containsExactly(new LessonPart("숙제 확인", 10), new LessonPart("개념", 30),
                new LessonPart("문제 풀이", 35), new LessonPart("정리 · 오답", 15));
        assertThat(plan.memoReflections()).containsExactly("12월 기말고사까지 남은 기간에 맞춰 진도를 거꾸로 짰어요");
    }

    @ParameterizedTest(name = "{0}주 → {1}")
    @CsvSource(delimiter = '|', value = {
            "4|1주, 2주, 3주, 4주",
            "24|1~4주, 5~14주, 15~20주, 21~24주",
            "48|1~8주, 9~27주, 28~39주, 40~48주",
            "5|1주, 2~3주, 4주, 5주",
            "2|1주, 2주",
            "1|1주"})
    @DisplayName("단계 주 수는 17% · 40% · 25% · 나머지이고, 마지막 단계는 1주 이상이며, 4주 미만이면 주 수만큼만 둔다")
    void 단계_주수(int weeks, String labels) {
        // when
        List<CurriculumPlan.StagePlan> stages = CurriculumRule.plan(
                input(weeks, 2, ConsultGoal.SCHOOL_EXAM, Subject.MATH, null, null), 45000).stages();

        // then
        assertThat(stages).extracting(CurriculumPlan.StagePlan::periodLabel).containsExactly(labels.split(", "));
        assertThat(stages.stream().mapToInt(CurriculumPlan.StagePlan::weeks).sum()).isEqualTo(weeks);
        assertThat(stages).allMatch(stage -> stage.weeks() >= 1);
        assertThat(stages.get(stages.size() - 1).name()).isEqualTo("시험 직전");
    }

    @ParameterizedTest(name = "주 {0}회 → {1}, 정산 {2}")
    @CsvSource(delimiter = '|', value = {"1|수|4", "2|수, 토|8", "3|월, 수, 금|8", "7|월, 화, 수, 목, 금, 토, 일|8"})
    @DisplayName("요일 제안과 정산 회차 = min(8, 주 n회 × 4)")
    void 요일_정산(int perWeek, String days, int settlement) {
        // when
        CurriculumPlan plan = CurriculumRule.plan(input(12, perWeek, ConsultGoal.SUNEUNG, Subject.MATH, null, null),
                45000);

        // then
        assertThat(plan.suggestion().days()).containsExactly(days.split(", "));
        assertThat(plan.suggestion().settlementLessons()).isEqualTo(settlement);
        assertThat(plan.suggestion().feeExample()).isEqualTo(settlement * 45000);
    }

    @Test
    @DisplayName("상담 메모 키워드는 반영 문구와 마지막 15분을 바꾼다")
    void 메모_반영() {
        // when
        CurriculumPlan plan = CurriculumRule.plan(input(12, 2, ConsultGoal.SUNEUNG, Subject.ENGLISH,
                "계산 실수가 많고 학원 숙제가 너무 많아서 그만뒀어요. 장문 독해가 느려요. 목표는 2등급", null), 45000);

        // then
        assertThat(plan.memoReflections()).containsExactly(
                "실수가 많다고 하셨어요 → 매 수업 마지막 15분은 실수 유형 점검",
                "학원 숙제가 많아 그만뒀다고 하셨어요 → 숙제는 30분 안에 끝나는 양으로",
                "장문 독해가 오래 걸린다고 하셨어요 → 매 수업 시간을 재고 지문 읽기",
                "목표 2등급 → 기출 유형 비중을 높였어요");
        assertThat(plan.lessonStructure().get(3).part()).isEqualTo("실수 점검");
        assertThat(CurriculumRule.plan(input(12, 2, ConsultGoal.SUNEUNG, Subject.ENGLISH, "독해가 약해요", null), 45000)
                .lessonStructure().get(3).part()).isEqualTo("시간 재고 독해");
    }

    @ParameterizedTest
    @EnumSource(value = Subject.class, names = "MATH", mode = EnumSource.Mode.EXCLUDE)
    @DisplayName("수학이 아니면 메모에 '계산 실수'가 있어도 반영 문구에 '계산'을 쓰지 않는다")
    void 수학_아니면_계산_실수_문구_없음(Subject subject) {
        // when
        CurriculumPlan plan = CurriculumRule.plan(input(12, 2, ConsultGoal.SCHOOL_EXAM, subject, "계산 실수가 많아요", null),
                45000);

        // then
        assertThat(plan.memoReflections()).contains("실수가 많다고 하셨어요 → 매 수업 마지막 15분은 실수 유형 점검");
        assertThat(plan.memoReflections()).noneMatch(note -> note.contains("계산"));
    }

    @Test
    @DisplayName("수학이고 메모에 '계산'이 있으면 '계산 실수' 문구, 없으면 '실수' 문구")
    void 수학_계산_실수_문구() {
        // when
        CurriculumPlan calculation = CurriculumRule.plan(input(12, 2, ConsultGoal.SCHOOL_EXAM, Subject.MATH,
                "계산 실수가 많아요", null), 45000);
        CurriculumPlan careless = CurriculumRule.plan(input(12, 2, ConsultGoal.SCHOOL_EXAM, Subject.MATH,
                "문제를 잘못 읽는 실수가 많아요", null), 45000);

        // then
        assertThat(calculation.memoReflections()).first()
                .isEqualTo("계산 실수가 많다고 하셨어요 → 매 수업 마지막 15분은 실수 유형 점검");
        assertThat(careless.memoReflections()).first()
                .isEqualTo("실수가 많다고 하셨어요 → 매 수업 마지막 15분은 실수 유형 점검");
    }

    @ParameterizedTest(name = "{0} 영어 첫 주교재 → {1}")
    @CsvSource({"초6, 리딩튜터 입문", "중2, 리딩튜터 입문", "고1, 수능특강 영어"})
    @DisplayName("영어 기본 주교재는 고등학생만 수능특강이고 초 · 중학생은 입문 교재다")
    void 영어_교재_학년대(String gradeLabel, String firstMain) {
        // given
        CurriculumInput input = new CurriculumInput("박도윤", gradeLabel, Subject.ENGLISH, "영어", "중위권",
                ConsultGoal.BASICS, ConsultGoal.BASICS.getLabel(), null, 12, 2, null);

        // when
        CurriculumPlan plan = CurriculumRule.plan(input, 45000);

        // then
        assertThat(plan.defaultTextbooks().mainCandidates().get(0)).isEqualTo(firstMain);
        assertThat(plan.stages().get(1).content()).contains(firstMain);
    }

    @Test
    @DisplayName("교재 기본표: 영어는 학년을 붙이지 않고 Unit(중학생은 입문 교재), 수학은 학년을 붙이고 단원, 표에 없는 과목은 기본서 · 문제집 · 실전서")
    void 교재_기본표() {
        // when
        CurriculumPlan english = CurriculumRule.plan(input(12, 2, ConsultGoal.SUNEUNG, Subject.ENGLISH, null, null),
                45000);
        CurriculumPlan math = CurriculumRule.plan(input(12, 2, ConsultGoal.SUNEUNG, Subject.MATH, null, null), 45000);
        CurriculumPlan other = CurriculumRule.plan(input(12, 2, ConsultGoal.SUNEUNG, Subject.OTHER, null, null), 45000);

        // then
        assertThat(english.defaultTextbooks().mainCandidates()).containsExactly("리딩튜터 입문", "리딩튜터 기본");
        assertThat(english.defaultTextbooks().sub()).isEqualTo("Grammar Zone 입문");
        assertThat(english.progressUnit()).isEqualTo(ProgressUnit.UNIT);
        assertThat(math.defaultTextbooks().mainCandidates()).containsExactly("개념원리 중2", "RPM 중2");
        assertThat(math.defaultTextbooks().sub()).isEqualTo("쎈 중2");
        assertThat(math.progressUnit()).isEqualTo(ProgressUnit.SECTION);
        assertThat(other.defaultTextbooks().mainCandidates()).containsExactly("코딩 기본서 중2", "코딩 실전서 중2");
    }

    @Test
    @DisplayName("시험이 없으면 목표 한 줄에 시험을 넣지 않는다")
    void 목표_한줄_시험_없음() {
        // when & then
        assertThat(CurriculumRule.plan(input(12, 2, ConsultGoal.ADVANCE, Subject.MATH, null, " "), 45000).goalLine())
                .isEqualTo("중위권 → 선행");
    }
}
