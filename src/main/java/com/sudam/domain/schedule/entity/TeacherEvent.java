package com.sudam.domain.schedule.entity;

import com.sudam.domain.schedule.enums.EventCategory;
import com.sudam.domain.tutoring.entity.Tutoring;
import com.sudam.domain.user.entity.TeacherProfile;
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

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * 선생님 일정 (ERD teacher_events, 5.1.3). 제목 없이 종류(기타는 직접 입력) · 날짜 · 학생 · 메모 · 공유 여부만 둔다.
 * 회차 · 정산에는 영향이 없고, 삭제하면 달력 · 캘린더 피드 · 학부모 링크에서 사라진다.
 */
@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Table(name = "teacher_events")
public class TeacherEvent extends BaseTimeEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "teacher_id", nullable = false)
    private TeacherProfile teacher;

    // '학생 없이'면 null.
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "tutoring_id")
    private Tutoring tutoring;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private EventCategory category;

    // '기타' 직접 입력 (#236). 다른 종류이거나 쓰지 않았으면 null. 선생님만 보고, 학부모 링크 · 캘린더 피드에는 보내지 않는다.
    @Column(length = 20)
    private String categoryOther;

    @Column(nullable = false)
    private LocalDate eventDate;

    // 선생님만 본다. 학부모 링크 · 캘린더 피드에는 보내지 않는다.
    @Column(length = 40)
    private String memo;

    @Column(nullable = false)
    private boolean shareWithParent;

    private LocalDateTime deletedAt;

    private TeacherEvent(TeacherProfile teacher) {
        this.teacher = teacher;
    }

    public static TeacherEvent create(TeacherProfile teacher, Tutoring tutoring, EventCategory category,
                                      String categoryOther, LocalDate eventDate, String memo,
                                      boolean shareWithParent) {
        TeacherEvent event = new TeacherEvent(teacher);
        event.update(tutoring, category, categoryOther, eventDate, memo, shareWithParent);
        return event;
    }

    /***
     * 함수 기능: 일정 내용을 통째로 바꾼다 (수정 시트는 모든 값을 다시 보낸다).
     */
    public void update(Tutoring tutoring, EventCategory category, String categoryOther, LocalDate eventDate,
                       String memo, boolean shareWithParent) {
        this.tutoring = tutoring;
        this.category = category;
        this.categoryOther = categoryOther;
        this.eventDate = eventDate;
        this.memo = memo;
        this.shareWithParent = shareWithParent;
    }

    public void delete(LocalDateTime at) {
        this.deletedAt = at;
    }

    public boolean isOwnedBy(Long teacherId) {
        return teacher.getId().equals(teacherId);
    }

    public boolean isDeleted() {
        return deletedAt != null;
    }
}
