package com.sudam.domain.curriculum;

import com.sudam.domain.consult.entity.ConsultStudent;
import com.sudam.domain.consult.enums.ConsultGoal;
import com.sudam.domain.consult.enums.CurrentLevel;
import com.sudam.domain.curriculum.entity.Curriculum;
import com.sudam.domain.curriculum.service.CurriculumDraft;
import com.sudam.domain.curriculum.service.CurriculumInput;
import com.sudam.domain.curriculum.service.CurriculumPlan;
import com.sudam.domain.curriculum.service.CurriculumRule;
import com.sudam.domain.intro.dto.IntroChoice;
import com.sudam.domain.tutoring.entity.Tutoring;
import com.sudam.domain.user.entity.TeacherProfile;
import com.sudam.domain.user.enums.Subject;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 커리큘럼 테스트용 값. 화면 예시(T-27) 박도윤 · 중2 수학 · 중위권 · 내신 대비 · 3개월 · 주 2회 · 12월 기말고사.
 */
public final class CurriculumFixtures {

    public static final int FEE_PER_LESSON = 45000;
    public static final int SCHOOL_YEAR = 2026;

    private CurriculumFixtures() {
    }

    public static ConsultStudent.Values values(String memo) {
        return ConsultStudent.Values.builder()
                .studentName("박도윤")
                .gradeLevel(8)
                .gradeSchoolYear(SCHOOL_YEAR)
                .subject(Subject.MATH)
                .currentLevel(CurrentLevel.MIDDLE)
                .goals(List.of(new IntroChoice<>(ConsultGoal.SCHOOL_EXAM, null)))
                .upcomingExam("12월 기말고사")
                .periodLabel("3개월")
                .periodWeeks(12)
                .frequencyLabel("주 2회")
                .lessonsPerWeek(2)
                .consultMemo(memo)
                .build();
    }

    public static ConsultStudent consultStudent(long id, TeacherProfile teacher, String memo) {
        ConsultStudent student = ConsultStudent.create(teacher, values(memo));
        ReflectionTestUtils.setField(student, "id", id);
        return student;
    }

    /***
     * 함수 기능: 이미 과외 중인 학생용으로 넣은 상담 학생 (#211).
     */
    public static ConsultStudent consultStudentFor(long id, TeacherProfile teacher, Tutoring target) {
        ConsultStudent student = ConsultStudent.createFor(teacher, values(null), target);
        ReflectionTestUtils.setField(student, "id", id);
        return student;
    }

    public static Tutoring tutoring(TeacherProfile teacher) {
        return Tutoring.builder().teacher(teacher).subjects(List.of(Subject.MATH)).studentName("박도윤")
                .gradeLevel(8).gradeSchoolYear(SCHOOL_YEAR).build();
    }

    public static Tutoring tutoring(long id, TeacherProfile teacher) {
        Tutoring tutoring = tutoring(teacher);
        ReflectionTestUtils.setField(tutoring, "id", id);
        return tutoring;
    }

    public static CurriculumInput input(String memo) {
        return new CurriculumInput("박도윤", "중2", Subject.MATH, "수학", "중위권", ConsultGoal.SCHOOL_EXAM, "내신 대비",
                "12월 기말고사", 12, 2, memo);
    }

    public static CurriculumPlan plan() {
        return CurriculumRule.plan(input("계산 실수가 많아요"), FEE_PER_LESSON);
    }

    public static CurriculumDraft draft(int stageCount, String tag) {
        List<CurriculumDraft.Stage> stages = java.util.stream.IntStream.rangeClosed(1, stageCount)
                .mapToObj(i -> new CurriculumDraft.Stage(tag + " 단계" + i, tag + " 내용" + i, "쎈 중2 " + i + "단원"))
                .toList();
        return new CurriculumDraft(stages, List.of(tag + " 주교재1", tag + " 주교재2"), tag + " 부교재");
    }

    /***
     * 함수 기능: 한 번 생성에 성공한 커리큘럼 (단계 4 · 교재 3, ID는 단계 1~4 · 교재 11~13).
     */
    public static Curriculum generated(long id, TeacherProfile teacher, ConsultStudent student, LocalDateTime at) {
        CurriculumPlan plan = plan();
        Curriculum curriculum = Curriculum.startFor(teacher, student, plan);
        ReflectionTestUtils.setField(curriculum, "id", id);
        curriculum.completeGeneration(plan, draft(plan.stages().size(), "AI"), at);
        for (int i = 0; i < curriculum.getStages().size(); i++) {
            ReflectionTestUtils.setField(curriculum.getStages().get(i), "id", (long) i + 1);
        }
        for (int i = 0; i < curriculum.getTextbooks().size(); i++) {
            ReflectionTestUtils.setField(curriculum.getTextbooks().get(i), "id", (long) i + 11);
        }
        return curriculum;
    }
}
