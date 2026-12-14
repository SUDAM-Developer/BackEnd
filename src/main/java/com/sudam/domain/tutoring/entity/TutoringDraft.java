package com.sudam.domain.tutoring.entity;

import com.sudam.domain.tutoring.dto.request.TutoringCreateRequest;
import com.sudam.domain.tutoring.enums.TutoringDraftStatus;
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
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.LocalDateTime;

/**
 * 과외 임시 저장 (ERD 9 tutoring_drafts, 1.2.2). 두 번째 학생 구독 입금 때 입력한 과외를 저장해 두고,
 * 구독이 승인되면 [이어서 만들기]로 같은 값을 POST /tutorings에 보내 과외를 만든다.
 *
 * <p>'저장본은 선생님당 1건'은 생성 열 saved_key + UNIQUE(teacher_id, saved_key)로 DB가 보장한다.
 * saved_key는 DB가 계산하는 열이라 엔티티에 매핑하지 않는다. 연락처가 들어 있어 탈퇴 때 행을 지운다.
 */
@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Table(name = "tutoring_drafts")
public class TutoringDraft extends BaseTimeEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "teacher_id", nullable = false)
    private TeacherProfile teacher;

    // POST /tutorings 요청 본문 그대로.
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(nullable = false)
    private TutoringCreateRequest payload;

    // 카드 'OO 과외 · 저장해 둔 정보' 표시용.
    @Column(length = 10)
    private String studentName;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private TutoringDraftStatus status;

    private LocalDateTime usedAt;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "used_tutoring_id")
    private Tutoring usedTutoring;

    private TutoringDraft(TeacherProfile teacher, TutoringCreateRequest payload) {
        this.teacher = teacher;
        this.status = TutoringDraftStatus.SAVED;
        overwrite(payload);
    }

    public static TutoringDraft save(TeacherProfile teacher, TutoringCreateRequest payload) {
        return new TutoringDraft(teacher, payload);
    }

    /***
     * 함수 기능: 다시 저장하면 같은 행의 입력값을 덮어쓴다 (임시 저장은 1건만, 1.2.2).
     */
    public void overwrite(TutoringCreateRequest payload) {
        this.payload = payload;
        this.studentName = payload.student().name();
    }

    /***
     * 함수 기능: [이어서 만들기]로 과외를 만들었다. 저장본은 사용됨이 되어 카드에서 사라진다.
     */
    public void markUsed(Tutoring tutoring, LocalDateTime at) {
        this.status = TutoringDraftStatus.USED;
        this.usedTutoring = tutoring;
        this.usedAt = at;
    }

    public boolean isSaved() {
        return status == TutoringDraftStatus.SAVED;
    }
}
