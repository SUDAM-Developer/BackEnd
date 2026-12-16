package com.sudam.domain.intro.entity;

import com.sudam.domain.intro.dto.IntroInputs;
import com.sudam.domain.intro.enums.IntroAiStatus;
import com.sudam.domain.intro.enums.IntroFillStatus;
import com.sudam.domain.intro.enums.IntroLengthMode;
import com.sudam.domain.intro.enums.IntroSectionKey;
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
import java.util.Map;
import java.util.Optional;

/**
 * 첫 과외 소개서 (ERD 2 teacher_intros, 11.2). 선생님당 1개. 입력값은 [무료 진단 받기] 전에 저장하고,
 * 칸(sections)은 AI 생성이 채운다. 다시 만들면 같은 행의 칸을 덮어쓴다.
 */
@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Table(name = "teacher_intros")
public class TeacherIntro extends BaseTimeEntity {

    // 이 시간이 지난 PENDING은 멈춘 생성으로 본다 (isGenerating).
    public static final Duration GENERATION_STALE_AFTER = Duration.ofMinutes(2);

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "teacher_id", nullable = false, unique = true)
    private TeacherProfile teacher;

    @Column(nullable = false, length = 24)
    private String schoolMajor;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(nullable = false)
    private IntroInputs inputs;

    @Column(length = 80)
    private String achievementLine;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private IntroLengthMode lengthMode;

    @Enumerated(EnumType.STRING)
    @Column(length = 10)
    private IntroAiStatus aiStatus;

    // 처음 생성에 성공한 시각 = 무료 진단 완료 (11.2.3). 설정의 '진단만 봄' 기준.
    private LocalDateTime diagnosedAt;

    private LocalDateTime generatedAt;

    private LocalDateTime copiedAt;

    @OrderBy("sortOrder ASC")
    @OneToMany(mappedBy = "intro", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<TeacherIntroSection> sections = new ArrayList<>();

    private TeacherIntro(TeacherProfile teacher, String schoolMajor, IntroInputs inputs, String achievementLine) {
        this.teacher = teacher;
        this.lengthMode = IntroLengthMode.NORMAL;
        updateInputs(schoolMajor, inputs, achievementLine);
    }

    public static TeacherIntro create(TeacherProfile teacher, String schoolMajor, IntroInputs inputs,
                                      String achievementLine) {
        return new TeacherIntro(teacher, schoolMajor, inputs, achievementLine);
    }

    /***
     * 함수 기능: 입력값을 덮어쓴다. 이미 만든 칸은 다시 만들기 전까지 그대로 둔다 (11.2.1 '다시 만들 때 불러옴').
     */
    public void updateInputs(String schoolMajor, IntroInputs inputs, String achievementLine) {
        this.schoolMajor = schoolMajor;
        this.inputs = inputs;
        this.achievementLine = achievementLine;
    }

    public void changeLength(IntroLengthMode lengthMode) {
        this.lengthMode = lengthMode;
    }

    public void markCopied(LocalDateTime at) {
        this.copiedAt = at;
    }

    /***
     * 함수 기능: 지금 생성 중인지 본다. 생성 도중 서버가 죽으면 PENDING이 남아 계속 409가 나므로,
     *          마지막 변경(PENDING으로 바꾼 시각)에서 GENERATION_STALE_AFTER가 지난 PENDING은 생성 중으로 보지 않는다.
     *          AI 호출은 최대 약 25초라 2분이면 살아 있는 생성을 놓치지 않는다.
     * @param now 지금 시각 (Clock 기준)
     */
    public boolean isGenerating(LocalDateTime now) {
        if (aiStatus != IntroAiStatus.PENDING) {
            return false;
        }
        LocalDateTime startedAt = getUpdatedAt();
        return startedAt == null || startedAt.isAfter(now.minus(GENERATION_STALE_AFTER));
    }

    // [무료 진단 받기] · [다시 만들기]: AI를 부르기 전에 생성 중으로 표시한다. 그동안 입력 저장 · 고치기는 409다.
    public void startGeneration() {
        this.aiStatus = IntroAiStatus.PENDING;
    }

    /***
     * 함수 기능: AI가 만든 8칸을 저장한다. 있던 칸은 제자리에서 덮어쓰고(고친 내용은 사라짐, 11.2.2) 없던 칸은 더한다.
     *          지우고 다시 넣으면 Hibernate가 INSERT를 DELETE보다 먼저 내보내 UNIQUE(intro_id, section_key)에 걸린다.
     * @param bodies 칸별 본문 (8칸 모두)
     * @param fillStatuses 칸별 진단 배지
     * @param now 생성 시각. 처음 성공이면 진단 시각도 된다
     */
    public void completeGeneration(Map<IntroSectionKey, String> bodies, Map<IntroSectionKey, IntroFillStatus> fillStatuses,
                                   LocalDateTime now) {
        bodies.forEach((key, body) -> findSection(key).ifPresentOrElse(
                section -> section.redraft(body, fillStatuses.get(key)),
                () -> sections.add(TeacherIntroSection.draft(this, key, body, fillStatuses.get(key)))));
        this.aiStatus = IntroAiStatus.DONE;
        this.generatedAt = now;
        if (this.diagnosedAt == null) {
            this.diagnosedAt = now;
        }
    }

    // 생성 실패 · 시간 초과: 입력값과 이전 칸은 그대로 두고 [다시 시도]를 보여 준다 (11.2.2).
    public void failGeneration() {
        this.aiStatus = IntroAiStatus.FAILED;
    }

    public boolean isDiagnosed() {
        return diagnosedAt != null;
    }

    public Optional<TeacherIntroSection> findSection(IntroSectionKey key) {
        return sections.stream().filter(section -> section.getSectionKey() == key).findFirst();
    }
}
