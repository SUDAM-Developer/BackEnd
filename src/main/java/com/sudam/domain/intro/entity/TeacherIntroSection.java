package com.sudam.domain.intro.entity;

import com.sudam.domain.intro.enums.IntroFillStatus;
import com.sudam.domain.intro.enums.IntroSectionKey;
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
 * 소개서 칸 (ERD 2 teacher_intro_sections). 소개서당 칸 키 1개씩, 최대 8칸.
 */
@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Table(name = "teacher_intro_sections")
public class TeacherIntroSection extends BaseTimeEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "intro_id", nullable = false)
    private TeacherIntro intro;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private IntroSectionKey sectionKey;

    @JdbcTypeCode(SqlTypes.TINYINT)
    @Column(nullable = false)
    private Integer sortOrder;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String body;

    // 'AI 초안' 배지. 선생님이 [직접 수정] → [완료]하면 false.
    @Column(nullable = false)
    private boolean isAiDraft;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private IntroFillStatus fillStatus;

    private TeacherIntroSection(TeacherIntro intro, IntroSectionKey sectionKey, String body,
                                IntroFillStatus fillStatus) {
        this.intro = intro;
        this.sectionKey = sectionKey;
        this.sortOrder = sectionKey.getSortOrder();
        this.body = body;
        this.isAiDraft = true;
        this.fillStatus = fillStatus;
    }

    /***
     * 함수 기능: AI가 만든 칸을 만든다. 생성 작업과 테스트가 쓴다.
     */
    public static TeacherIntroSection draft(TeacherIntro intro, IntroSectionKey sectionKey, String body,
                                            IntroFillStatus fillStatus) {
        return new TeacherIntroSection(intro, sectionKey, body, fillStatus);
    }

    /***
     * 함수 기능: 선생님이 고친 본문을 저장하고 'AI 초안' 배지를 뗀다 (11.2.4).
     */
    /***
     * 함수 기능: [다시 만들기]로 받은 새 본문으로 덮어쓴다. 'AI 초안' 배지가 다시 붙는다.
     */
    public void redraft(String body, IntroFillStatus fillStatus) {
        this.body = body;
        this.fillStatus = fillStatus;
        this.isAiDraft = true;
    }

    public void edit(String body) {
        this.body = body;
        this.isAiDraft = false;
    }

    // 글자 수 (11.2.4 '지금 n자'). 한글 · 이모지도 한 글자로 센다.
    public int length() {
        return body.codePointCount(0, body.length());
    }
}
