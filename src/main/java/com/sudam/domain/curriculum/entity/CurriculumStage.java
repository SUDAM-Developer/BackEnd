package com.sudam.domain.curriculum.entity;

import com.sudam.global.entity.BaseTimeEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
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
 * 기간별 계획 한 단계 (ERD curriculum_stages). 커리큘럼당 sort_order 하나씩.
 */
@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Table(name = "curriculum_stages")
public class CurriculumStage extends BaseTimeEntity {

    private static final int CONTENT_MAX = 200;
    private static final int PROGRESS_TEXT_MAX = 50;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "curriculum_id", nullable = false)
    private Curriculum curriculum;

    @JdbcTypeCode(SqlTypes.TINYINT)
    @Column(nullable = false)
    private Integer sortOrder;

    @JdbcTypeCode(SqlTypes.TINYINT)
    @Column(nullable = false)
    private Integer weeks;

    // '1~2주'
    @Column(nullable = false, length = 20)
    private String periodLabel;

    @Column(nullable = false, length = 30)
    private String name;

    // [고치기] 대상
    @Column(nullable = false, length = 200)
    private String content;

    @Column(length = 50)
    private String progressText;

    private CurriculumStage(Curriculum curriculum, int sortOrder) {
        this.curriculum = curriculum;
        this.sortOrder = sortOrder;
    }

    static CurriculumStage of(Curriculum curriculum, int sortOrder) {
        return new CurriculumStage(curriculum, sortOrder);
    }

    // [다시 만들기]: 같은 단계 행을 새 내용으로 덮어쓴다.
    void overwrite(int weeks, String periodLabel, String name, String content, String progressText) {
        this.weeks = weeks;
        this.periodLabel = periodLabel;
        this.name = name;
        this.content = content;
        this.progressText = progressText;
    }

    // 주교재를 바꾸면 내용 · 진도의 이전 교재 이름을 새 이름으로 바꾼다. 컬럼 길이를 넘으면 자른다.
    void replaceTextbookName(String previous, String next) {
        this.content = cut(content.replace(previous, next), CONTENT_MAX);
        if (progressText != null) {
            this.progressText = cut(progressText.replace(previous, next), PROGRESS_TEXT_MAX);
        }
    }

    private static String cut(String text, int max) {
        return text.length() <= max ? text : text.substring(0, max);
    }

    // [고치기] → [완료] (11.4.2). 바뀌었는지 돌려준다.
    boolean editContent(String content) {
        if (this.content.equals(content)) {
            return false;
        }
        this.content = content;
        return true;
    }
}
