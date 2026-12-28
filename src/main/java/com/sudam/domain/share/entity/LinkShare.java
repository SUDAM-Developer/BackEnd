package com.sudam.domain.share.entity;

import com.sudam.domain.participant.entity.Participant;
import com.sudam.domain.share.enums.ShareChannel;
import com.sudam.domain.share.enums.ShareKind;
import com.sudam.domain.share.enums.ShareSentVia;
import com.sudam.domain.share.enums.ShareSourceType;
import com.sudam.domain.share.enums.ShareStatus;
import com.sudam.domain.share.exception.ShareException;
import com.sudam.domain.share.exception.code.ShareErrorCode;
import com.sudam.domain.tutoring.entity.Tutoring;
import com.sudam.domain.user.entity.TeacherProfile;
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
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.EnumSet;
import java.util.Set;

// 카카오톡 공유 기록. 선생님이 카카오톡 공유 창을 열 때 REQUESTED로 만들고, 보낸 것이 확인되면 SENT가 된다.
@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Table(
        name = "link_shares",
        indexes = {
                @Index(name = "idx_link_shares_tutoring_kind_requested", columnList = "tutoring_id, kind, requested_at"),
                @Index(name = "idx_link_shares_source", columnList = "source_type, source_id"),
                @Index(name = "idx_link_shares_teacher_status_sent", columnList = "teacher_id, status, sent_at")
        }
)
public class LinkShare {

    // 선생님이 직접 [보냈어요]로 보냄 처리하는 종류.
    private static final Set<ShareKind> MANUAL_SENDABLE_KINDS = EnumSet.of(
            ShareKind.INVITE, ShareKind.INVITE_RESEND, ShareKind.FIRST_INVOICE,
            ShareKind.LESSON_UPDATE, ShareKind.HOMEWORK, ShareKind.MAKEUP, ShareKind.LESSON_PLAN);

    // 카카오 공유 serverCallbackArgs에 실어 보낼 발송 ID.
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "teacher_id", nullable = false)
    private TeacherProfile teacher;

    // 상담 단계 수업 계획서는 과외 · 참여자가 없다.
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "tutoring_id")
    private Tutoring tutoring;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "participant_id")
    private Participant participant;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private ShareKind kind;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ShareChannel channel;

    @Enumerated(EnumType.STRING)
    @Column(length = 30)
    private ShareSourceType sourceType;

    private Long sourceId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ShareStatus status;

    @Enumerated(EnumType.STRING)
    @Column(length = 20)
    private ShareSentVia sentVia;

    // 웹훅 CHAT_TYPE · HASH_CHAT_ID (웹훅과 함께 채운다).
    @Column(length = 20)
    private String chatType;

    @Column(length = 100)
    private String hashChatId;

    @Column(nullable = false)
    private LocalDateTime requestedAt;

    private LocalDateTime sentAt;

    // 받는 사람이 이 공유의 링크를 처음 연 시각. 근황 · 숙제만 남긴다 (다른 종류의 확인함은 LinkShareRepository.CONFIRMED가 판단).
    // LinkShareRepository.markViewed만 쓴다. 웹훅 · [보냈어요]가 먼저 읽어 둔 공유를 저장하면서 그 사이에 남은 값을 지우지 않게 엔티티 저장에서는 뺀다.
    @Column(updatable = false)
    private LocalDateTime viewedAt;

    private LinkShare(Participant participant, ShareKind kind, ShareSourceType sourceType, Long sourceId,
                      LocalDateTime requestedAt) {
        this.tutoring = participant.getTutoring();
        this.teacher = participant.getTutoring().getTeacher();
        this.participant = participant;
        this.kind = kind;
        this.channel = ShareChannel.KAKAO_SHARE;
        this.sourceType = sourceType;
        this.sourceId = sourceId;
        this.status = ShareStatus.REQUESTED;
        this.requestedAt = requestedAt;
    }

    /***
     * 함수 기능: 선생님이 카카오톡 공유 창을 열 때 공유 기록을 REQUESTED로 만든다.
     * @param participant 받는 사람 (과외 · 선생님을 함께 조회한 것)
     * @param kind        공유 종류
     * @param sourceType  원인 데이터 종류
     * @param sourceId    원인 데이터 ID
     * @param requestedAt 공유 창을 연 시각
     * @return 저장 전 LinkShare
     */
    public static LinkShare request(Participant participant, ShareKind kind, ShareSourceType sourceType,
                                    Long sourceId, LocalDateTime requestedAt) {
        return new LinkShare(participant, kind, sourceType, sourceId, requestedAt);
    }

    /***
     * 함수 기능: 학부모가 링크를 처음 열어 초대를 수락한 기록을 만든다. 카톡으로 보낸 것이 아니라 서버가 남기는 열람 기록이다.
     * @param participant 초대를 수락한 학부모 (과외 · 선생님을 함께 조회한 것)
     * @param acceptedAt  수락 시각
     * @return 저장 전 LinkShare
     */
    public static LinkShare inviteAccepted(Participant participant, LocalDateTime acceptedAt) {
        LinkShare share = new LinkShare(participant, ShareKind.INVITE_ACCEPTED, null, null, acceptedAt);
        share.channel = ShareChannel.LINK_PAGE;
        share.status = ShareStatus.VIEWED;
        share.sentVia = ShareSentVia.SYSTEM;
        share.sentAt = acceptedAt;
        return share;
    }

    /***
     * 함수 기능: 선생님이 일정을 학부모 링크에 공유한 기록을 만든다.
     * @param participant 링크가 있는 학부모 (과외 · 선생님을 함께 조회한 것)
     * @param eventId     공유한 선생님 일정
     * @param sharedAt    공유를 켜고 저장한 시각
     * @return 저장 전 LinkShare
     */
    public static LinkShare eventShared(Participant participant, Long eventId, LocalDateTime sharedAt) {
        LinkShare share = new LinkShare(participant, ShareKind.EVENT_SHARE, ShareSourceType.TEACHER_EVENT, eventId,
                sharedAt);
        share.channel = ShareChannel.LINK_PAGE;
        share.status = ShareStatus.SENT;
        share.sentVia = ShareSentVia.SYSTEM;
        share.sentAt = sharedAt;
        return share;
    }

    /***
     * 함수 기능: 선생님이 카카오톡 공유 창에서 보낸 뒤 [보냈어요]를 누르면 이 공유를 SENT(MANUAL)로 바꾼다.
     * @param sentAt 보낸 것으로 확인한 시각
     */
    public void markSentByTeacher(LocalDateTime sentAt) {
        if (!MANUAL_SENDABLE_KINDS.contains(kind)) {
            throw new ShareException(ShareErrorCode.NOT_MANUAL_SENDABLE_KIND);
        }
        if (status == ShareStatus.SENT) {
            return;
        }
        if (status != ShareStatus.REQUESTED) {
            throw new ShareException(ShareErrorCode.SHARE_DISMISSED);
        }
        this.status = ShareStatus.SENT;
        this.sentVia = ShareSentVia.MANUAL;
        this.sentAt = sentAt;
    }

    /***
     * 함수 기능: 카카오톡 공유 웹훅(메시지 전달 성공)을 받으면 이 공유를 SENT(WEBHOOK)로 바꾸고 채팅방 정보를 남긴다.
     * @param chatType   웹훅 CHAT_TYPE
     * @param hashChatId 웹훅 HASH_CHAT_ID
     * @param sentAt     웹훅을 받은 시각
     */
    public void markSentByWebhook(String chatType, String hashChatId, LocalDateTime sentAt) {
        // 이미 링크를 열람한 경우에는 return
        if (status == ShareStatus.VIEWED) {
            return;
        }
        // REQUESTED와 DISMISSED(먼저 연 공유 창에서 늦게 보낸 것)는 실제로 전달됐으므로 SENT로 바꾼다.
        if (status != ShareStatus.SENT) {
            this.status = ShareStatus.SENT;
            this.sentVia = ShareSentVia.WEBHOOK;
            this.sentAt = sentAt;
        }
        this.chatType = chatType;
        this.hashChatId = hashChatId;
    }
}
