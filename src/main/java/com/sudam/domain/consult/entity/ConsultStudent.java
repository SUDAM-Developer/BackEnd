package com.sudam.domain.consult.entity;

import com.sudam.domain.consult.enums.ConsultGoal;
import com.sudam.domain.consult.enums.CurrentLevel;
import com.sudam.domain.intro.dto.IntroChoice;
import com.sudam.domain.tutoring.entity.Tutoring;
import com.sudam.domain.tutoring.enums.TutoringStatus;
import com.sudam.domain.user.entity.TeacherProfile;
import com.sudam.domain.user.enums.Subject;
import com.sudam.global.entity.BaseTimeEntity;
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
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 상담 학생 정보 (ERD consult_students, 11.3.1). 첫 과외 준비 ② '학생 정보 넣기'에서 저장하고 커리큘럼 초안의 재료가 된다.
 * 기간 · 수업 횟수는 화면 라벨과 계산용 숫자를 함께 저장한다. 과외로 만든 뒤(tutoring 연결)에는 고칠 수 없다.
 */
@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Table(name = "consult_students")
public class ConsultStudent extends BaseTimeEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "teacher_id", nullable = false)
    private TeacherProfile teacher;

    @Column(length = 10)
    private String studentName;

    @JdbcTypeCode(SqlTypes.TINYINT)
    @Column(nullable = false)
    private Integer gradeLevel;

    @Column(length = 20)
    private String gradeOther;

    @JdbcTypeCode(SqlTypes.SMALLINT)
    @Column(nullable = false)
    private Integer gradeSchoolYear;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Subject subject;

    @Column(length = 20)
    private String subjectOther;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private CurrentLevel currentLevel;

    @Column(length = 20)
    private String currentLevelOther;

    // 고른 순서. 1개 이상 (2차 QA 복수 선택, #231)
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(nullable = false)
    private List<IntroChoice<ConsultGoal>> goals;

    @Column(length = 50)
    private String upcomingExam;

    @Column(nullable = false, length = 20)
    private String periodLabel;

    @JdbcTypeCode(SqlTypes.TINYINT)
    @Column(nullable = false)
    private Integer periodWeeks;

    @Column(nullable = false, length = 20)
    private String frequencyLabel;

    @JdbcTypeCode(SqlTypes.TINYINT)
    @Column(nullable = false)
    private Integer lessonsPerWeek;

    // 학부모 · 학생에게 공개하지 않는다.
    @Column(columnDefinition = "text")
    private String consultMemo;

    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "tutoring_id", unique = true)
    private Tutoring tutoring;

    // 이미 과외 중인 학생의 커리큘럼을 받을 때 그 과외 (7.2.3). 확정 연결하기 전까지는 tutoring이 비어 있다.
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "target_tutoring_id")
    private Tutoring targetTutoring;

    private LocalDateTime deletedAt;

    private ConsultStudent(TeacherProfile teacher) {
        this.teacher = teacher;
    }

    public static ConsultStudent create(TeacherProfile teacher, Values values) {
        ConsultStudent consultStudent = new ConsultStudent(teacher);
        consultStudent.update(values);
        return consultStudent;
    }

    /***
     * 함수 기능: 이미 과외 중인 학생용으로 만든다 (7.2.3). 커리큘럼을 받은 뒤 이 과외에 확정 연결한다.
     * @param targetTutoring 커리큘럼을 받을 기존 과외 (내 수업 중 과외인지는 부르는 쪽이 확인한다)
     */
    public static ConsultStudent createFor(TeacherProfile teacher, Values values, Tutoring targetTutoring) {
        ConsultStudent consultStudent = create(teacher, values);
        consultStudent.targetTutoring = targetTutoring;
        return consultStudent;
    }

    /***
     * 함수 기능: 입력값 전체를 덮어쓴다. 과외로 만든 뒤인지는 부르는 쪽이 먼저 확인한다.
     */
    public void update(Values values) {
        this.studentName = values.studentName();
        this.gradeLevel = values.gradeLevel();
        this.gradeOther = values.gradeOther();
        this.gradeSchoolYear = values.gradeSchoolYear();
        this.subject = values.subject();
        this.subjectOther = values.subjectOther();
        this.currentLevel = values.currentLevel();
        this.currentLevelOther = values.currentLevelOther();
        this.goals = List.copyOf(values.goals());
        this.upcomingExam = values.upcomingExam();
        this.periodLabel = values.periodLabel();
        this.periodWeeks = values.periodWeeks();
        this.frequencyLabel = values.frequencyLabel();
        this.lessonsPerWeek = values.lessonsPerWeek();
        this.consultMemo = values.consultMemo();
    }

    public boolean isOwnedBy(Long teacherId) {
        return teacher.getId().equals(teacherId);
    }

    public boolean isDeleted() {
        return deletedAt != null;
    }

    // 과외로 만든 뒤에는 읽기 전용이다 (커리큘럼과 같음).
    /***
     * 함수 기능: 커리큘럼으로 만든 과외를 연결한다 (11.4.3). 연결 뒤에는 학생 정보를 고칠 수 없다 (CONSULT409_1).
     */
    public void linkTutoring(Tutoring tutoring) {
        this.tutoring = tutoring;
    }

    /***
     * 함수 기능: 이 상담 학생이 어느 기존 과외용인지 돌려준다. 과외가 끝났거나 지워졌으면 연결할 수 없으므로 null이다.
     * @return 수업 중인 대상 과외 ID, 없으면 null
     */
    public Long activeTargetTutoringId() {
        if (targetTutoring == null || targetTutoring.isDeleted()
                || targetTutoring.getStatus() != TutoringStatus.ACTIVE) {
            return null;
        }
        return targetTutoring.getId();
    }

    public boolean isReadOnly() {
        return tutoring != null;
    }

    /**
     * 저장할 값 묶음. 칩 · 기타 정리와 주 수 계산은 서비스가 끝낸 값이다.
     */
    @Builder
    public record Values(String studentName, int gradeLevel, String gradeOther, int gradeSchoolYear,
                         Subject subject, String subjectOther, CurrentLevel currentLevel, String currentLevelOther,
                         List<IntroChoice<ConsultGoal>> goals, String upcomingExam, String periodLabel,
                         int periodWeeks, String frequencyLabel, int lessonsPerWeek, String consultMemo) {
    }
}
