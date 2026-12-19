package com.sudam.domain.report.entity;

import com.sudam.domain.cycle.entity.Cycle;
import com.sudam.domain.record.enums.Understanding;
import com.sudam.domain.report.enums.AiStatus;
import com.sudam.domain.report.enums.CommentSource;
import com.sudam.domain.report.enums.DeliveryMethod;
import com.sudam.domain.report.enums.ReportStatus;
import com.sudam.domain.report.exception.ReportException;
import com.sudam.domain.report.exception.code.ReportErrorCode;
import com.sudam.domain.tutoring.entity.Tutoring;
import com.sudam.global.entity.BaseTimeEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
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

/**
 * 정산 리포트 (사이클당 1개). 정산 회차를 채운 기록 저장 순간 그 사이클의 기록으로 통계를 계산해 저장한다.
 * 발송 전에는 기록을 고치면 통계를 다시 계산하고, 발송 후에는 바꾸지 않는 스냅샷이다. AI 코멘트 초안(ai_*)은 #146에서 추가했고, 예약 발송 컬럼은 해당 기능과 함께 추가한다.
 */
@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Table(
        name = "settlement_reports",
        indexes = @Index(name = "idx_settlement_reports_tutoring_status", columnList = "tutoring_id, status")
)
public class SettlementReport extends BaseTimeEntity {

    // 이 시간이 지난 PENDING은 멈춘 생성으로 본다. AI 호출은 최대 약 25초라 1분이면 살아 있는 생성을 놓치지 않는다.
    public static final Duration AI_STALE_AFTER = Duration.ofMinutes(1);

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "tutoring_id", nullable = false)
    private Tutoring tutoring;

    // 사이클당 리포트 1개. UNIQUE라 같은 사이클을 두 번 정산하면 저장 단계에서 막힌다.
    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "cycle_id", nullable = false, unique = true)
    private Cycle cycle;

    // 진행한 인정 회차 수
    @JdbcTypeCode(SqlTypes.TINYINT)
    @Column(nullable = false)
    private Integer completedCount;

    // 정산 회차 (정산 시점 정책 값)
    @JdbcTypeCode(SqlTypes.TINYINT)
    @Column(nullable = false)
    private Integer targetCount;

    // 사이클 기간 안의 휴강(CANCELED) 회차 수
    @JdbcTypeCode(SqlTypes.TINYINT)
    @Column(nullable = false)
    private Integer canceledCount;

    // 숙제 수행률 %. 지난 숙제 결과가 있는 기록이 하나도 없으면 null
    @JdbcTypeCode(SqlTypes.TINYINT)
    private Integer homeworkRate;

    // 직전 사이클 리포트의 숙제 수행률. 비교 표시용 스냅샷이며 직전 리포트가 없으면 null
    @JdbcTypeCode(SqlTypes.TINYINT)
    private Integer prevHomeworkRate;

    // 이해도 상 · 중 · 하 횟수
    @JdbcTypeCode(SqlTypes.TINYINT)
    @Column(nullable = false)
    private Integer understandingHigh;

    @JdbcTypeCode(SqlTypes.TINYINT)
    @Column(nullable = false)
    private Integer understandingMedium;

    @JdbcTypeCode(SqlTypes.TINYINT)
    @Column(nullable = false)
    private Integer understandingLow;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ReportStatus status;

    // 발송될 코멘트. AI 초안이 들어오거나 선생님이 저장하기 전에는 null
    @Column(columnDefinition = "TEXT")
    private String comment;

    // 'AI 초안' 배지. 코멘트가 없으면 null
    @Enumerated(EnumType.STRING)
    @Column(length = 20)
    private CommentSource commentSource;

    // 선생님이 코멘트를 확인한 시각. null이면 발송할 수 없다
    private LocalDateTime commentReviewedAt;

    @Enumerated(EnumType.STRING)
    @Column(length = 20)
    private DeliveryMethod deliveryMethod;

    // 첫 발송 확인 시각. 이후 내용이 고정된다
    private LocalDateTime sentAt;

    // AI 초안 원본. 선생님이 저장한 코멘트와 비교해 출처(AI_DRAFT · AI_EDITED)를 정한다
    @Column(columnDefinition = "TEXT")
    private String aiDraftComment;

    // AI가 부드럽게 바꾼 문장. 초안이 없으면 null
    @JdbcTypeCode(SqlTypes.JSON)
    private List<SoftenedSentence> aiSoftenedSentences;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private AiStatus aiStatus;

    // 마지막 초안 생성 시각. #95 '기록이 바뀌었어요'의 비교 기준
    private LocalDateTime aiGeneratedAt;

    /***
     * 함수 기능: 정산 시점에 계산한 통계로 리포트를 만든다. 상태는 GENERATED로 시작한다.
     */
    @Builder
    private SettlementReport(Tutoring tutoring, Cycle cycle, int completedCount, int targetCount, int canceledCount,
                             Integer homeworkRate, Integer prevHomeworkRate,
                             int understandingHigh, int understandingMedium, int understandingLow) {
        this.tutoring = tutoring;
        this.cycle = cycle;
        this.completedCount = completedCount;
        this.targetCount = targetCount;
        this.canceledCount = canceledCount;
        this.homeworkRate = homeworkRate;
        this.prevHomeworkRate = prevHomeworkRate;
        this.understandingHigh = understandingHigh;
        this.understandingMedium = understandingMedium;
        this.understandingLow = understandingLow;
        this.status = ReportStatus.GENERATED;
        this.aiStatus = AiStatus.PENDING;
    }

    // 발송 전(ReportStatus=GENERATED) 리포트의 기록이 바뀌었을 때 통계를 다시 계산한 값으로 바꾼다.
    public void recalculate(Integer homeworkRate, int understandingHigh, int understandingMedium,
                            int understandingLow) {
        this.homeworkRate = homeworkRate;
        this.understandingHigh = understandingHigh;
        this.understandingMedium = understandingMedium;
        this.understandingLow = understandingLow;
    }

    /***
     * 함수 기능: AI 초안을 넣는다. 코멘트 · 원본 · 부드럽게 바꾼 문장을 바꾸고,
     *          확인을 해제하고(다시 확인해야 발송), 생성 상태를 DONE으로, 생성 시각을 남긴다.
     *          시드는 생성 시각을 모르므로 null을 넘긴다 (그러면 '기록이 바뀌었어요'를 비교하지 않는다).
     * @param text              초안 코멘트
     * @param softenedSentences 부드럽게 바꾼 문장
     * @param generatedAt       생성 시각. 모르면 null
     * @throws ReportException 이미 발송한 리포트면 REPORT409_1
     */
    public void applyAiDraft(String text, List<SoftenedSentence> softenedSentences, LocalDateTime generatedAt) {
        if (status == ReportStatus.SENT) {
            throw new ReportException(ReportErrorCode.REPORT_ALREADY_SENT);
        }
        this.comment = text;
        this.aiDraftComment = text;
        this.commentSource = CommentSource.AI_DRAFT;
        this.commentReviewedAt = null;
        this.aiStatus = AiStatus.DONE;
        this.aiSoftenedSentences = softenedSentences;
        this.aiGeneratedAt = generatedAt;
    }

    // 자동 생성 결과를 넣어도 되는지. 시드 초안 · 선생님이 먼저 쓴 코멘트 · 발송한 리포트는 덮어쓰지 않는다
    public boolean isAwaitingAutoDraft() {
        return aiStatus == AiStatus.PENDING && comment == null && status != ReportStatus.SENT;
    }

    public void failDraft() {
        this.aiStatus = AiStatus.FAILED;
    }

    public void skipDraft() {
        this.aiStatus = AiStatus.SKIPPED;
    }

    /***
     * 함수 기능: 화면에 보일 생성 상태를 구한다. 생성 도중 서버가 재시작되면 PENDING이 남으므로,
     *          마지막 변경에서 AI_STALE_AFTER가 지난 PENDING은 FAILED로 본다. DB 값은 바꾸지 않는다.
     * @param now 지금 시각 (Clock 기준)
     * @return 화면에 보일 생성 상태
     */
    public AiStatus aiStatusAt(LocalDateTime now) {
        if (aiStatus == AiStatus.PENDING && getUpdatedAt().plus(AI_STALE_AFTER).isBefore(now)) {
            return AiStatus.FAILED;
        }
        return aiStatus;
    }

    /***
     * 함수 기능: AI 초안을 만든 뒤 회차 기록이 바뀌었는지 본다 ('기록이 바뀌었어요').
     * @param lastRecordUpdatedAt 사이클 인정 회차 기록의 가장 늦은 수정 시각
     * @return 기록이 초안보다 나중에 바뀌었으면 true
     */
    public boolean isDraftOutdated(LocalDateTime lastRecordUpdatedAt) {
        return status != ReportStatus.SENT && aiGeneratedAt != null && lastRecordUpdatedAt.isAfter(aiGeneratedAt);
    }

    /***
     * 함수 기능: 선생님이 코멘트를 저장하고 확인한다. 출처는 AI 초안과 비교해 정한다.
     *          초안 그대로면 AI_DRAFT('AI 초안' 표시 유지), 고쳤으면 AI_EDITED, AI 초안이 없었으면 TEACHER.
     * @param text       저장할 코멘트
     * @param reviewedAt 확인 시각
     */
    public void reviewComment(String text, LocalDateTime reviewedAt) {
        if (status == ReportStatus.SENT) {
            throw new ReportException(ReportErrorCode.REPORT_ALREADY_SENT);
        }
        this.comment = text;
        this.commentSource = sourceOf(text);
        this.commentReviewedAt = reviewedAt;
    }

    private CommentSource sourceOf(String text) {
        if (aiDraftComment == null) {
            return CommentSource.TEACHER;
        }
        return text.equals(aiDraftComment) ? CommentSource.AI_DRAFT : CommentSource.AI_EDITED;
    }

    /***
     * 함수 기능: 발송 전 리포트의 회차 기록이 바뀌었을 때 코멘트 확인을 해제한다. 코멘트 · 출처는 그대로 둔다.
     *          코멘트의 숫자가 바뀐 통계와 어긋난 채 나가지 않도록, 선생님이 다시 확인해야 발송할 수 있다.
     *          발송한 리포트는 내용이 고정이라 바꾸지 않는다.
     */
    public void resetReview() {
        if (status == ReportStatus.SENT) {
            return;
        }
        this.commentReviewedAt = null;
    }

    /***
     * 함수 기능: 카카오톡 공유를 마친 리포트를 발송 완료로 바꾼다.
     *          공유를 다시 한 경우(이미 SENT)는 첫 발송 시각을 그대로 둔다.
     * @param sentAt 발송 확인 시각
     */
    public void markSent(LocalDateTime sentAt) {
        if (status == ReportStatus.SENT) {
            return;
        }
        if (!isCommentReviewed()) {
            throw new ReportException(ReportErrorCode.COMMENT_NOT_REVIEWED);
        }
        this.status = ReportStatus.SENT;
        this.deliveryMethod = DeliveryMethod.KAKAO_SHARE;
        this.sentAt = sentAt;
    }

    public boolean isCommentReviewed() {
        return commentReviewedAt != null;
    }

    /***
     * 함수 기능: 이해도 상 · 중 · 하 횟수로 이 사이클의 이해도 수준을 구한다.
     *          상 3 · 중 2 · 하 1점의 가중평균이 2.5 이상이면 HIGH, 1.5 이상이면 MEDIUM, 그 아래는 LOW.
     * @return 이해도 수준. 이해도 기록이 하나도 없으면 빈 값
     */
    public Optional<Understanding> understandingLevel() {
        int total = understandingHigh + understandingMedium + understandingLow;
        if (total == 0) {
            return Optional.empty();
        }
        // 평균을 실수로 나누면 2.5 같은 경계에서 오차가 날 수 있어, 양변에 2 × 총 횟수를 곱해 정수로 비교한다.
        int doubledScore = 2 * (3 * understandingHigh + 2 * understandingMedium + understandingLow);
        if (doubledScore >= 5 * total) {
            return Optional.of(Understanding.HIGH);
        }
        if (doubledScore >= 3 * total) {
            return Optional.of(Understanding.MEDIUM);
        }
        return Optional.of(Understanding.LOW);
    }
}
