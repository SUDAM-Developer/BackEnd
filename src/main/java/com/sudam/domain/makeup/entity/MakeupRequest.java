package com.sudam.domain.makeup.entity;

import com.sudam.domain.makeup.enums.MakeupRequestStatus;
import com.sudam.domain.makeup.exception.MakeupException;
import com.sudam.domain.makeup.exception.code.MakeupErrorCode;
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

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Table(name = "makeup_requests")
public class MakeupRequest extends BaseTimeEntity {

    // 학부모 답을 48시간 기다리면 선생님이 다시 확인한다 (T-12 예외)
    private static final Duration REPLY_WAIT = Duration.ofHours(48);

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

    /***
     * 함수 기능: 학부모가 고른 후보로 보강 일정을 확정한다.
     * @param parent 후보를 고른 학부모
     * @param makeupSession 고른 후보로 만든 보강 예정 회차
     * @param selectedAt 고른 시각
     * @throws MakeupException 선택 대기(SENT)가 아니면 MAKEUP409_4
     */
    public void select(Participant parent, Session makeupSession, LocalDateTime selectedAt) {
        if (status != MakeupRequestStatus.SENT) {
            throw new MakeupException(MakeupErrorCode.ALREADY_ANSWERED);
        }
        this.status = MakeupRequestStatus.SELECTED;
        this.selectedBy = parent;
        this.selectedAt = selectedAt;
        this.makeupSession = makeupSession;
    }

    /***
     * 함수 기능: 학부모가 다른 날짜를 요청한다. 이미 요청했으면 처음 요청 시각을 그대로 두고 성공으로 본다.
     * @param requestedAt 요청한 시각
     * @throws MakeupException 이미 확정이면 MAKEUP409_4
     */
    public void requestOtherDate(LocalDateTime requestedAt) {
        if (status == MakeupRequestStatus.SELECTED) {
            throw new MakeupException(MakeupErrorCode.ALREADY_ANSWERED);
        }
        if (status == MakeupRequestStatus.SENT) {
            this.status = MakeupRequestStatus.OTHER_DATE_REQUESTED;
            this.otherDateRequestedAt = requestedAt;
        }
    }

    /***
     * 함수 기능: 학부모가 아직 고를 수 있는 후보(시작 시각이 지나지 않은 것)가 하나라도 남았는지 확인한다.
     * @param now 서버 현재 시각
     * @return 고를 수 있는 후보가 있으면 true
     */
    public boolean hasSelectableCandidateAt(LocalDateTime now) {
        return candidates.stream().anyMatch(candidate -> !candidate.isExpiredAt(now));
    }

    /***
     * 함수 기능: 선택 대기(SENT)인데 후보가 모두 지나 학부모가 더 고를 수 없는지 확인한다 (학부모 화면 '후보날짜 만료').
     * @param now 서버 현재 시각
     * @return 선택 대기이고 고를 수 있는 후보가 없으면 true
     */
    public boolean isExpiredAt(LocalDateTime now) {
        return status == MakeupRequestStatus.SENT && !hasSelectableCandidateAt(now);
    }

    /***
     * 함수 기능: 학부모가 고른 후보로 만든 보강 회차를 꺼낸다.
     * @return 확정(SELECTED)이면 보강 회차, 아니면 빈 값
     */
    public Optional<Session> selectedMakeupSession() {
        return status == MakeupRequestStatus.SELECTED ? Optional.ofNullable(makeupSession) : Optional.empty();
    }

    // 홈 '보강 답변 확인'에 잡히는지: 다른 날짜 요청 · 후보 모두 지남 · 지금 후보로 보낸 카톡이 48시간 무응답.
    // lastSharedAt은 마지막으로 보낸 보강 카톡 시각이고, 보낸 적이 없으면 null이다.
    public boolean needsReplyCheckAt(LocalDateTime now, LocalDateTime lastSharedAt) {
        if (status == MakeupRequestStatus.OTHER_DATE_REQUESTED || isExpiredAt(now)) {
            return true;
        }
        return status == MakeupRequestStatus.SENT && isCandidatesShared(lastSharedAt)
                && !lastSharedAt.plus(REPLY_WAIT).isAfter(now);
    }

    // 지금 후보를 카톡으로 보냈는지. 후보 저장 뒤 공유 창을 닫았으면 false (학생 상세 · 일정의 [카톡 보내기] 표시).
    // lastSharedAt은 마지막으로 보낸 보강 카톡 시각이고, 보낸 적이 없으면 null이다.
    public boolean isCandidatesShared(LocalDateTime lastSharedAt) {
        return lastSharedAt != null && !lastSharedAt.isBefore(candidatesSentAt);
    }

    // '보강 답변 확인'에 잡힌 요청에만 새 후보를 보낸다. 답을 기다리는 중에 바꾸면 학부모가 옛 후보 순번으로 고를 수 있다.
    public void resend(List<MakeupCandidate> candidates, LocalDateTime sentAt, LocalDateTime lastSharedAt) {
        if (status == MakeupRequestStatus.SELECTED) {
            throw new MakeupException(MakeupErrorCode.ALREADY_ANSWERED);
        }
        if (!needsReplyCheckAt(sentAt, lastSharedAt)) {
            throw new MakeupException(MakeupErrorCode.OPEN_CANDIDATES_LEFT);
        }
        this.status = MakeupRequestStatus.SENT;
        this.candidates = List.copyOf(candidates);
        this.candidatesSentAt = sentAt;
    }
}
