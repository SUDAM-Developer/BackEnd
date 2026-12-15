package com.sudam.domain.curriculum.entity;

import com.sudam.domain.curriculum.enums.CurriculumTextbookRole;
import com.sudam.domain.tutoring.enums.ProgressUnit;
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
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * 커리큘럼 교재 (ERD curriculum_textbooks). 주교재 후보 2개 + 부교재 1개. 교재 내용 · 목차는 저장하지 않는다 (저작권).
 */
@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Table(name = "curriculum_textbooks")
public class CurriculumTextbook extends BaseTimeEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "curriculum_id", nullable = false)
    private Curriculum curriculum;

    @Column(nullable = false, length = 20)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private CurriculumTextbookRole role;

    // 고른 주교재 (후보 중 1개만)
    @Column(nullable = false)
    private boolean isSelected;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private ProgressUnit progressUnit;

    @Column(length = 5)
    private String customUnitLabel;

    @JdbcTypeCode(SqlTypes.TINYINT)
    @Column(nullable = false)
    private Integer sortOrder;

    private CurriculumTextbook(Curriculum curriculum, int sortOrder) {
        this.curriculum = curriculum;
        this.sortOrder = sortOrder;
    }

    static CurriculumTextbook of(Curriculum curriculum, int sortOrder) {
        return new CurriculumTextbook(curriculum, sortOrder);
    }

    // [다시 만들기]: 같은 순서의 행을 새 교재로 덮어쓴다.
    void overwrite(String name, CurriculumTextbookRole role, boolean isSelected, ProgressUnit progressUnit) {
        this.name = name;
        this.role = role;
        this.isSelected = isSelected;
        this.progressUnit = progressUnit;
        this.customUnitLabel = null;
    }

    boolean isMainCandidate() {
        return role == CurriculumTextbookRole.MAIN_CANDIDATE;
    }

    // 주교재 칩 선택. 바뀌었는지 돌려준다.
    boolean select(boolean selected) {
        if (this.isSelected == selected) {
            return false;
        }
        this.isSelected = selected;
        return true;
    }
}
