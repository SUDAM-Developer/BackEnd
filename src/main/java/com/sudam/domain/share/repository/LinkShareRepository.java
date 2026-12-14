package com.sudam.domain.share.repository;

import com.sudam.domain.share.entity.LinkShare;
import com.sudam.domain.share.enums.ShareKind;
import com.sudam.domain.share.enums.ShareSentVia;
import com.sudam.domain.share.enums.ShareSourceType;
import com.sudam.domain.share.enums.ShareStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.Optional;

public interface LinkShareRepository extends JpaRepository<LinkShare, Long> {

    // 로그인한 선생님의 공유 기록만 찾는다 (teacher_profiles.id = users.id).
    Optional<LinkShare> findByIdAndTeacherId(Long id, Long teacherId);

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
