package com.sudam.domain.share.repository;

import com.sudam.domain.share.entity.LinkShare;
import com.sudam.domain.share.enums.ShareKind;
import com.sudam.domain.share.enums.ShareSentVia;
import com.sudam.domain.share.enums.ShareSourceType;
import com.sudam.domain.share.enums.ShareStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface LinkShareRepository extends JpaRepository<LinkShare, Long> {

    // 발송 기록 조회의 공통 FROM. 받는 사람 · 과외를 한 번에 가져와 N+1을 막는다 (둘 다 ManyToOne이라 페이지 쿼리에 써도 된다).
    // 상담 단계 수업 계획서는 받는 사람 · 과외가 없어 left join이다. 건수 쿼리는 fetch 없이 같은 조인을 쓴다.
    String HISTORY_FROM = " from LinkShare s left join fetch s.participant p left join fetch s.tutoring t ";
    String HISTORY_COUNT_FROM = " from LinkShare s left join s.participant p ";

    // 발송 기록 '확인함'(#123): 받는 사람이 링크를 열어 확인한 공유. 열람을 따로 기록하는 종류만 판단할 수 있다.
    // 정산 리포트 = 그 받는 사람의 리포트 열람, 초대 = 초대 수락, 보강 = 학부모가 후보를 고르거나 다른 날짜를 요청함.
    // 근황 · 숙제 = 그 회차 링크를 연 시각(viewed_at)이 있음 (#232).
    // 보강은 후보를 다시 보내면 SENT로 돌아가므로, 이 공유 뒤에 다른 날짜를 요청한 적이 있으면 확인함으로 본다 (#172).
    String CONFIRMED = """
             ((s.kind = com.sudam.domain.share.enums.ShareKind.SETTLEMENT_REPORT
                   and exists (select 1 from SettlementReportView v
                               where v.id.reportId = s.sourceId and v.id.participantId = p.id))
               or (s.kind in (com.sudam.domain.share.enums.ShareKind.INVITE,
                              com.sudam.domain.share.enums.ShareKind.INVITE_RESEND)
                   and p.notificationConsent = com.sudam.domain.participant.enums.NotificationConsent.AGREED)
               or (s.kind = com.sudam.domain.share.enums.ShareKind.MAKEUP
                   and exists (select 1 from MakeupRequest m
                               where m.id = s.sourceId
                                 and (m.status <> com.sudam.domain.makeup.enums.MakeupRequestStatus.SENT
                                      or m.otherDateRequestedAt > s.requestedAt)))
               or (s.kind in (com.sudam.domain.share.enums.ShareKind.LESSON_UPDATE,
                              com.sudam.domain.share.enums.ShareKind.HOMEWORK)
                   and s.viewedAt is not null))
            """;

    // 로그인한 선생님의 공유 기록만 찾는다 (teacher_profiles.id = users.id).
    Optional<LinkShare> findByIdAndTeacherId(Long id, Long teacherId);

    // 선생님의 REQUESTED 공유
    long countByTeacherIdAndStatus(Long teacherId, ShareStatus status);

    // 설정 '발송 기록 N건': 보냄 · 확인함 탭에 보이는 공유 (SENT · VIEWED)
    long countByTeacherIdAndStatusIn(Long teacherId, Collection<ShareStatus> statuses);

    // 홈 할 일 '안 보낸 카톡'을 누르면 열 가장 오래된 카드.
    Optional<LinkShare> findFirstByTeacherIdAndStatusOrderByRequestedAtAsc(Long teacherId, ShareStatus status);

    // 보강 요청별 마지막으로 보낸(SENT) 보강 카톡 시각. 홈 '보강 답변 확인'의 48시간과 후보 다시 보내기에 쓴다.
    // 보낸 카톡이 없는 요청은 결과에 없다.
    @Query("""
            select new com.sudam.domain.share.repository.MakeupShareSentAt(s.sourceId, max(s.sentAt))
            from LinkShare s
            where s.kind = com.sudam.domain.share.enums.ShareKind.MAKEUP
              and s.status = com.sudam.domain.share.enums.ShareStatus.SENT
              and s.sourceId in :makeupRequestIds
            group by s.sourceId
            """)
    List<MakeupShareSentAt> findLastMakeupSentAt(@Param("makeupRequestIds") Collection<Long> makeupRequestIds);

    // 발송 기록 '보냄': SENT 중 확인함이 아닌 것. 보낸 시각 최신순.
    @Query(value = "select s" + HISTORY_FROM
            + "where s.teacher.id = :teacherId and s.status = com.sudam.domain.share.enums.ShareStatus.SENT"
            + " and not" + CONFIRMED
            + "order by s.sentAt desc, s.id desc",
            countQuery = "select count(s)" + HISTORY_COUNT_FROM
                    + "where s.teacher.id = :teacherId and s.status = com.sudam.domain.share.enums.ShareStatus.SENT"
                    + " and not" + CONFIRMED)
    Page<LinkShare> findSentHistory(@Param("teacherId") Long teacherId, Pageable pageable);

    // 발송 기록 '확인함': SENT 중 확인한 것 + 서버가 남긴 초대 수락 기록(VIEWED). 보낸 시각 최신순.
    @Query(value = "select s" + HISTORY_FROM
            + "where s.teacher.id = :teacherId"
            + " and ((s.status = com.sudam.domain.share.enums.ShareStatus.SENT and" + CONFIRMED + ")"
            + " or s.status = com.sudam.domain.share.enums.ShareStatus.VIEWED)"
            + " order by s.sentAt desc, s.id desc",
            countQuery = "select count(s)" + HISTORY_COUNT_FROM
                    + "where s.teacher.id = :teacherId"
                    + " and ((s.status = com.sudam.domain.share.enums.ShareStatus.SENT and" + CONFIRMED + ")"
                    + " or s.status = com.sudam.domain.share.enums.ShareStatus.VIEWED)")
    Page<LinkShare> findConfirmedHistory(@Param("teacherId") Long teacherId, Pageable pageable);

    // 발송 기록 '발송 전': 공유 창만 연 REQUESTED. 공유 창을 연 시각 최신순 (DISMISSED는 넣지 않는다).
    @Query(value = "select s" + HISTORY_FROM
            + "where s.teacher.id = :teacherId and s.status = com.sudam.domain.share.enums.ShareStatus.REQUESTED"
            + " order by s.requestedAt desc, s.id desc",
            countQuery = "select count(s)" + HISTORY_COUNT_FROM
                    + "where s.teacher.id = :teacherId and s.status = com.sudam.domain.share.enums.ShareStatus.REQUESTED")
    Page<LinkShare> findNotSentHistory(@Param("teacherId") Long teacherId, Pageable pageable);

    // 같은 종류 · 같은 원인 · 같은 받는 사람의 이전 REQUESTED를 DISMISSED로 바꾼다.
    @Modifying
    @Query("""
            update LinkShare s set s.status = com.sudam.domain.share.enums.ShareStatus.DISMISSED
            where s.kind = :kind
              and (s.sourceType = :sourceType or (s.sourceType is null and :sourceType is null))
              and (s.sourceId = :sourceId or (s.sourceId is null and :sourceId is null))
              and s.participant.id = :participantId
              and s.status = com.sudam.domain.share.enums.ShareStatus.REQUESTED
            """)
    int dismissRequested(@Param("kind") ShareKind kind,
                         @Param("sourceType") ShareSourceType sourceType,
                         @Param("sourceId") Long sourceId,
                         @Param("participantId") Long participantId);

    // 받는 사람이 링크를 열면 그 사람 · 그 원인의 공유에 처음 연 시각을 남긴다. 이미 연 공유는 그대로다.
    // [보냈어요]나 웹훅보다 먼저 열 수 있어 REQUESTED도 남긴다 (SENT가 되는 순간 확인함이 된다).
    @Modifying
    @Query("""
            update LinkShare s set s.viewedAt = :viewedAt
            where s.kind = :kind and s.sourceType = :sourceType and s.sourceId = :sourceId
              and s.participant.id = :participantId
              and s.status in (com.sudam.domain.share.enums.ShareStatus.REQUESTED,
                               com.sudam.domain.share.enums.ShareStatus.SENT)
              and s.viewedAt is null
            """)
    int markViewed(@Param("kind") ShareKind kind,
                   @Param("sourceType") ShareSourceType sourceType,
                   @Param("sourceId") Long sourceId,
                   @Param("participantId") Long participantId,
                   @Param("viewedAt") LocalDateTime viewedAt);

    // 원인 데이터의 그 종류 REQUESTED 공유를 모두 SENT로 바꾼다.
    @Modifying
    @Query("""
            update LinkShare s set s.status = :sent, s.sentVia = :sentVia, s.sentAt = :sentAt
            where s.kind = :kind and s.sourceType = :sourceType and s.sourceId = :sourceId
              and s.status = com.sudam.domain.share.enums.ShareStatus.REQUESTED
            """)
    int markRequestedSent(@Param("kind") ShareKind kind,
                          @Param("sourceType") ShareSourceType sourceType,
                          @Param("sourceId") Long sourceId,
                          @Param("sent") ShareStatus sent,
                          @Param("sentVia") ShareSentVia sentVia,
                          @Param("sentAt") LocalDateTime sentAt);
}
