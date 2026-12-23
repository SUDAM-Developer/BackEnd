package com.sudam.domain.intro.entity;

import com.sudam.domain.intro.dto.IntroDraftInputs;
import com.sudam.domain.user.entity.TeacherProfile;
import com.sudam.global.entity.BaseTimeEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * 소개서 입력 임시 저장 (ERD 2 teacher_intro_input_drafts, 11.2.1). 선생님당 1개.
 * 정식 저장(PUT /intros/me)에 성공하거나 탈퇴하면 행을 지운다.
 */
@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Table(name = "teacher_intro_input_drafts")
public class TeacherIntroInputDraft extends BaseTimeEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "teacher_id", nullable = false, unique = true)
    private TeacherProfile teacher;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(nullable = false)
    private IntroDraftInputs inputs;

    private TeacherIntroInputDraft(TeacherProfile teacher, IntroDraftInputs inputs) {
        this.teacher = teacher;
        this.inputs = inputs;
    }

    public static TeacherIntroInputDraft create(TeacherProfile teacher, IntroDraftInputs inputs) {
        return new TeacherIntroInputDraft(teacher, inputs);
    }

    public void overwrite(IntroDraftInputs inputs) {
        this.inputs = inputs;
    }
}
