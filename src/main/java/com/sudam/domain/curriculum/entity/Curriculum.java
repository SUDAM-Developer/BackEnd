package com.sudam.domain.curriculum.entity;

import com.sudam.domain.consult.entity.ConsultStudent;
import com.sudam.domain.curriculum.dto.CurriculumSuggestion;
import com.sudam.domain.curriculum.dto.LessonPart;
import com.sudam.domain.curriculum.enums.CurriculumAiStatus;
import com.sudam.domain.curriculum.enums.CurriculumTextbookRole;
import com.sudam.domain.curriculum.service.CurriculumDraft;
import com.sudam.domain.curriculum.service.CurriculumPlan;
import com.sudam.domain.payment.entity.CurriculumPass;
import com.sudam.domain.tutoring.entity.Tutoring;
import com.sudam.domain.user.entity.TeacherProfile;
import com.sudam.global.entity.BaseTimeEntity;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OneToOne;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * 커리큘럼 (ERD curricula, 11.4). 상담 학생 1명당 1개이고 [다시 만들기]는 같은 행을 덮어쓴다.
 * 숫자(주 수 · 회차 · 요일 · 정산)는 규칙이, 단계 이름 · 내용 · 교재는 AI가 만든다.
 */
@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Table(name = "curricula")
public class Curriculum extends BaseTimeEntity {

    // 이 시간이 지난 PENDING은 멈춘 생성으로 본다 (isGenerating). AI 호출은 최대 약 25초다.
    public static final Duration GENERATION_STALE_AFTER = Duration.ofMinutes(2);

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "teacher_id", nullable = false)
    private TeacherProfile teacher;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "consult_student_id", nullable = false, unique = true)
    private ConsultStudent consultStudent;

    // 11.4.3으로 과외를 만들면 연결한다 (B2-b). 연결 뒤에는 [다시 만들기]를 막는다.
    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "tutoring_id", unique = true)
    private Tutoring tutoring;

    // 처음 생성에 성공할 때 쓴 이용권. 다시 만들기는 차감하지 않는다.
    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "pass_id", unique = true)
    private CurriculumPass pass;

    @Column(length = 100)
    private String goal;

    @JdbcTypeCode(SqlTypes.TINYINT)
    @Column(nullable = false)
    private Integer totalWeeks;

    @JdbcTypeCode(SqlTypes.TINYINT)
    @Column(nullable = false)
    private Integer lessonsPerWeek;

    @JdbcTypeCode(SqlTypes.SMALLINT)
    @Column(nullable = false)
    private Integer minutesPerLesson;

    @JdbcTypeCode(SqlTypes.JSON)
    private List<LessonPart> lessonStructure;

    @JdbcTypeCode(SqlTypes.JSON)
    private CurriculumSuggestion suggestion;

    @JdbcTypeCode(SqlTypes.JSON)
    private List<String> memoReflections;

    @Enumerated(EnumType.STRING)
    @Column(length = 10)
    private CurriculumAiStatus aiStatus;

    @Column(nullable = false)
    private boolean isAiDraft;

    // 처음 생성에 성공한 시각. 준비 카드 ③ '커리큘럼을 받음'의 기준이고, 없으면 화면에 보이지 않는다.
    private LocalDateTime generatedAt;

    // 선생님이 주교재 · 기간별 계획을 고친 시각 (수업 계획서 '선생님이 계획을 수정했어요').
    private LocalDateTime contentUpdatedAt;

    private LocalDateTime handedOffAt;

    @Column(length = 64, unique = true)
    private String planToken;

    private LocalDateTime planTokenIssuedAt;

    private LocalDateTime planSharedAt;

    private LocalDateTime deletedAt;

    @OrderBy("sortOrder ASC")
    @OneToMany(mappedBy = "curriculum", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<CurriculumStage> stages = new ArrayList<>();

    @OrderBy("sortOrder ASC")
    @OneToMany(mappedBy = "curriculum", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<CurriculumTextbook> textbooks = new ArrayList<>();

    private Curriculum(TeacherProfile teacher, ConsultStudent consultStudent, int totalWeeks, int lessonsPerWeek,
                       int minutesPerLesson) {
        this.teacher = teacher;
        this.consultStudent = consultStudent;
        this.totalWeeks = totalWeeks;
        this.lessonsPerWeek = lessonsPerWeek;
        this.minutesPerLesson = minutesPerLesson;
        this.isAiDraft = true;
        this.aiStatus = CurriculumAiStatus.PENDING;
    }

    /***
     * 함수 기능: 처음 [커리큘럼 초안 받기]에서 생성 중(PENDING) 행을 만든다. 단계 · 교재는 생성이 성공하면 채운다.
     */
    public static Curriculum startFor(TeacherProfile teacher, ConsultStudent consultStudent, CurriculumPlan plan) {
        return new Curriculum(teacher, consultStudent, plan.totalWeeks(), plan.lessonsPerWeek(),
                plan.minutesPerLesson());
    }

    /***
     * 함수 기능: 지금 생성 중인지 본다. 서버가 생성 도중 죽어 PENDING이 남으면 계속 409가 나므로
     *          마지막 변경(PENDING으로 바꾼 시각)에서 GENERATION_STALE_AFTER가 지난 PENDING은 생성 중으로 보지 않는다.
     */
    public boolean isGenerating(LocalDateTime now) {
        if (aiStatus != CurriculumAiStatus.PENDING) {
            return false;
        }
        LocalDateTime startedAt = getUpdatedAt();
        return startedAt == null || startedAt.isAfter(now.minus(GENERATION_STALE_AFTER));
    }

    // [다시 만들기] · [다시 시도]
    public void startGeneration() {
        this.aiStatus = CurriculumAiStatus.PENDING;
    }

    // 생성 실패: 이용권은 차감하지 않고 이전 내용은 그대로 둔다 (11.3.1 · 11.5.3).
    public void failGeneration() {
        this.aiStatus = CurriculumAiStatus.FAILED;
    }

    public boolean isGenerated() {
        return generatedAt != null;
    }

    public boolean hasPass() {
        return pass != null;
    }

    public boolean isLinkedToTutoring() {
        return tutoring != null;
    }

    /***
     * 함수 기능: [이 커리큘럼으로 과외 만들기]를 누른 시각을 처음 한 번만 남긴다 (준비 카드 ④ 다시 시작, 11.4.3).
     *          과외 만들기 중간에 나갔다 다시 눌러도 처음 시각을 유지한다.
     */
    public void handOff(LocalDateTime now) {
        if (this.handedOffAt == null) {
            this.handedOffAt = now;
        }
    }

    /***
     * 함수 기능: 이 커리큘럼으로 만든 과외를 연결한다 (준비 카드 ④, 학생 상세 [커리큘럼 보기]).
     *          [과외 만들기]를 누르지 않고 바로 만든 경우도 있어 넘긴 시각이 없으면 함께 남긴다.
     *          연결 뒤에는 다시 만들기가 막힌다 (CURRICULUM409_2).
     */
    public void linkTutoring(Tutoring tutoring, LocalDateTime now) {
        this.tutoring = tutoring;
        handOff(now);
    }

    // 처음 생성이 성공한 트랜잭션에서만 부른다.
    public void attachPass(CurriculumPass pass) {
        this.pass = pass;
    }

    /***
     * 함수 기능: 규칙 값과 AI 값으로 커리큘럼을 채운다. 단계 · 교재는 sort_order 기준으로 제자리에서 덮어쓴다
     *          (지우고 다시 넣으면 Hibernate가 INSERT를 DELETE보다 먼저 내보내 UNIQUE(curriculum_id, sort_order)에 걸린다).
     *          고친 내용은 사라지고 'AI 초안'으로 돌아간다. 첫 주교재 후보를 고른 상태로 둔다.
     */
    public void completeGeneration(CurriculumPlan plan, CurriculumDraft draft, LocalDateTime now) {
        this.goal = plan.goalLine();
        this.totalWeeks = plan.totalWeeks();
        this.lessonsPerWeek = plan.lessonsPerWeek();
        this.minutesPerLesson = plan.minutesPerLesson();
        this.lessonStructure = plan.lessonStructure();
        this.suggestion = plan.suggestion();
        this.memoReflections = plan.memoReflections();

        List<CurriculumPlan.StagePlan> stagePlans = plan.stages();
        for (int i = 0; i < stagePlans.size(); i++) {
            CurriculumPlan.StagePlan stagePlan = stagePlans.get(i);
            CurriculumDraft.Stage written = draft.stages().get(i);
            stageAt(stagePlan.sortOrder()).overwrite(stagePlan.weeks(), stagePlan.periodLabel(), written.name(),
                    written.content(), written.progressText());
        }
        stages.removeIf(stage -> stage.getSortOrder() > stagePlans.size());

        List<String> mains = draft.mainTextbooks();
        for (int i = 0; i < mains.size(); i++) {
            textbookAt(i + 1).overwrite(mains.get(i), CurriculumTextbookRole.MAIN_CANDIDATE, i == 0,
                    plan.progressUnit());
        }
        textbookAt(mains.size() + 1).overwrite(draft.subTextbook(), CurriculumTextbookRole.SUB, false,
                plan.progressUnit());
        textbooks.removeIf(textbook -> textbook.getSortOrder() > mains.size() + 1);

        this.isAiDraft = true;
        this.aiStatus = CurriculumAiStatus.DONE;
        if (this.generatedAt == null) {
            this.generatedAt = now;
        }
    }

    public Optional<CurriculumTextbook> findMainCandidate(Long textbookId) {
        return textbooks.stream()
                .filter(textbook -> textbook.getId().equals(textbookId) && textbook.isMainCandidate())
                .findFirst();
    }

    /***
     * 함수 기능: 주교재 칩을 고른다 (11.4.2). 바뀌었는지 돌려준다. 바뀌면 'AI 초안' 표시가 사라진다.
     * @param target 이 커리큘럼의 주교재 후보 ({@link #findMainCandidate})
     */
    public boolean selectMainTextbook(CurriculumTextbook target) {
        String previous = textbooks.stream()
                .filter(textbook -> textbook.isMainCandidate() && textbook.isSelected())
                .map(CurriculumTextbook::getName)
                .findFirst().orElse(null);
        boolean changed = false;
        for (CurriculumTextbook textbook : textbooks) {
            if (textbook.isMainCandidate()) {
                changed |= textbook.select(textbook == target);
            }
        }
        if (changed) {
            this.isAiDraft = false;
            // 단계 글은 처음 주교재 이름으로 쓰여 있어, 고른 주교재 이름으로 바꾼다.
            if (previous != null) {
                stages.forEach(stage -> stage.replaceTextbookName(previous, target.getName()));
            }
        }
        return changed;
    }

    /***
     * 함수 기능: 단계 내용을 고친다 (11.4.2). 바뀌었는지 돌려준다. 바뀌면 'AI 초안' 표시가 사라진다.
     * @param stage 이 커리큘럼의 단계 ({@link #findStage})
     */
    public boolean editStage(CurriculumStage stage, String content) {
        boolean changed = stage.editContent(content);
        if (changed) {
            this.isAiDraft = false;
        }
        return changed;
    }

    // 고치기에서 무엇이든 바뀌었으면 수정 시각을 남긴다 (계획서 '수정했어요').
    public void markContentEdited(LocalDateTime now) {
        this.contentUpdatedAt = now;
    }

    public Optional<CurriculumStage> findStage(int sortOrder) {
        return stages.stream().filter(stage -> stage.getSortOrder() == sortOrder).findFirst();
    }

    private CurriculumStage stageAt(int sortOrder) {
        return findStage(sortOrder).orElseGet(() -> {
            CurriculumStage created = CurriculumStage.of(this, sortOrder);
            stages.add(created);
            return created;
        });
    }

    private CurriculumTextbook textbookAt(int sortOrder) {
        return textbooks.stream().filter(textbook -> textbook.getSortOrder() == sortOrder).findFirst()
                .orElseGet(() -> {
                    CurriculumTextbook created = CurriculumTextbook.of(this, sortOrder);
                    textbooks.add(created);
                    return created;
                });
    }
}
