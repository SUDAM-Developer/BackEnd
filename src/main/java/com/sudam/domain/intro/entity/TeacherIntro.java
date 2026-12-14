package com.sudam.domain.intro.entity;

import com.sudam.domain.intro.dto.IntroInputs;
import com.sudam.domain.intro.enums.IntroAiStatus;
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

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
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

    public boolean isGenerating() {
        return aiStatus == IntroAiStatus.PENDING;
    }

    public boolean isDiagnosed() {
        return diagnosedAt != null;
    }

    public Optional<TeacherIntroSection> findSection(IntroSectionKey key) {
        return sections.stream().filter(section -> section.getSectionKey() == key).findFirst();
    }
}
