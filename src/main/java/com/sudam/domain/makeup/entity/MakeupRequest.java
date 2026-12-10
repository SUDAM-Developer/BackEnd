package com.sudam.domain.makeup.entity;

import com.sudam.domain.makeup.enums.MakeupRequestStatus;
import com.sudam.domain.participant.entity.Participant;
import com.sudam.domain.session.entity.Session;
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

@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Table(name = "makeup_requests")
public class MakeupRequest extends BaseTimeEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // 보강할 휴강 회차
    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "canceled_session_id", nullable = false, unique = true)
    private Session canceledSession;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private MakeupRequestStatus status;

    // 선생님이 고른 후보 1~3개
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(nullable = false)
    private List<MakeupCandidate> candidates;

    // 지금 후보를 보낸 시각. 다시 보내면 갱신한다
    @Column(nullable = false)
    private LocalDateTime candidatesSentAt;

    private LocalDateTime otherDateRequestedAt;

    // 먼저 고른 학부모
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "selected_by")
    private Participant selectedBy;

    private LocalDateTime selectedAt;

    // 학부모가 고른 뒤 생긴 보강 회차
    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "makeup_session_id", unique = true)
    private Session makeupSession;

    @Builder(access = AccessLevel.PRIVATE)
    private MakeupRequest(Session canceledSession, MakeupRequestStatus status, List<MakeupCandidate> candidates,
                          LocalDateTime candidatesSentAt) {
        this.canceledSession = canceledSession;
        this.status = status;
        this.candidates = candidates;
        this.candidatesSentAt = candidatesSentAt;
    }

    /***
     * 함수 기능: 휴강 회차에 보강 후보를 처음 보내는 요청을 만든다.
     * @param canceledSession 보강할 휴강 회차 (미인정)
     * @param candidates 검사를 마친 후보 1~3개
     * @param sentAt 후보를 보낸 시각
     * @return SENT 보강 요청
     */
    public static MakeupRequest send(Session canceledSession, List<MakeupCandidate> candidates,
                                     LocalDateTime sentAt) {
        return MakeupRequest.builder()
                .canceledSession(canceledSession)
                .status(MakeupRequestStatus.SENT)
                .candidates(List.copyOf(candidates))
                .candidatesSentAt(sentAt)
                .build();
    }
}
