package com.sudam.domain.schedule.repository;

import com.sudam.domain.schedule.entity.CalendarSubscription;
import com.sudam.domain.schedule.enums.CalendarOwnerType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface CalendarSubscriptionRepository extends JpaRepository<CalendarSubscription, Long> {

    // 선생님의 살아 있는 구독 (주인마다 1개).
    Optional<CalendarSubscription> findByOwnerTypeAndTeacherIdAndRevokedAtIsNull(CalendarOwnerType ownerType,
                                                                                 Long teacherId);

    Optional<CalendarSubscription> findByToken(String token);

    // 탈퇴하면 선생님 피드를 모두 폐기한다 (피드에 학생 이름이 들어 있다).
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update CalendarSubscription c set c.revokedAt = local datetime "
            + "where c.teacher.id = :teacherId and c.revokedAt is null")
    int revokeAllByTeacherId(@Param("teacherId") Long teacherId);
}
