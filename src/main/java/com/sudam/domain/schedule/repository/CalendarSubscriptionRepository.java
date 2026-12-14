package com.sudam.domain.schedule.repository;

import com.sudam.domain.schedule.entity.CalendarSubscription;
import com.sudam.domain.schedule.enums.CalendarOwnerType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.Optional;

public interface CalendarSubscriptionRepository extends JpaRepository<CalendarSubscription, Long> {

    // 선생님의 살아 있는 구독 (주인마다 1개).
    Optional<CalendarSubscription> findByOwnerTypeAndTeacherIdAndRevokedAtIsNull(CalendarOwnerType ownerType,
                                                                                 Long teacherId);

    // 학부모 참여자의 살아 있는 구독 (참여자마다 1개).
    Optional<CalendarSubscription> findByOwnerTypeAndParticipantIdAndRevokedAtIsNull(CalendarOwnerType ownerType,
                                                                                     Long participantId);

    Optional<CalendarSubscription> findByToken(String token);

    // 탈퇴하면 선생님 피드를 모두 폐기한다 (피드에 학생 이름이 들어 있다).
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update CalendarSubscription c set c.revokedAt = local datetime "
            + "where c.teacher.id = :teacherId and c.revokedAt is null")
    int revokeAllByTeacherId(@Param("teacherId") Long teacherId);

    // 링크 재발급 · 참여자 삭제 때 그 참여자의 구독을 폐기한다 (9.2.3).
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update CalendarSubscription c set c.revokedAt = :now "
            + "where c.participant.id = :participantId and c.revokedAt is null")
    int revokeAllByParticipantId(@Param("participantId") Long participantId, @Param("now") LocalDateTime now);
}
