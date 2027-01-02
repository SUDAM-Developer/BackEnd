package com.sudam.domain.participant.repository;

import com.sudam.domain.participant.entity.Participant;
import com.sudam.domain.participant.enums.NotificationConsent;
import com.sudam.domain.participant.enums.ParticipantRole;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface ParticipantRepository extends JpaRepository<Participant, Long> {

    // 링크 토큰으로 참여자를 찾는다. 링크 화면이 과외 삭제 여부 · 선생님 이름 · 선생님 탈퇴 여부를 쓰므로
    // 과외 · 선생님 · 선생님 회원을 함께 가져온다.
    @Query("""
            select p from Participant p join fetch p.tutoring t join fetch t.teacher tp join fetch tp.user
            where p.linkToken = :linkToken
            """)
    Optional<Participant> findWithTutoringByLinkToken(@Param("linkToken") String linkToken);

    // 과외들의 카톡 공유를 받을 수 있는 학부모(삭제 안 됨 · 링크 토큰 있음)를 한 번에 모은다. 과외 순 · 등록 순.
    // 리포트 상세 · 입금 현황이 공유 정보 생성(POST /shares)의 받는 사람으로 내려준다.
    @Query("""
            select p from Participant p
            where p.tutoring.id in :tutoringIds
              and p.role = com.sudam.domain.participant.enums.ParticipantRole.PARENT
              and p.removedAt is null and p.linkToken is not null
            order by p.tutoring.id, p.id
            """)
    List<Participant> findShareableParents(@Param("tutoringIds") Collection<Long> tutoringIds);

    // 과외들의 학부모 중 삭제되지 않은 것 (링크 토큰 유무와 무관). 과외 순 · 등록 순.
    // 학생 목록이 학부모 연결 요약(parentStatus)을 과외 수와 상관없이 한 번에 계산할 때 쓴다.
    @Query("""
            select p from Participant p
            where p.tutoring.id in :tutoringIds
              and p.role = com.sudam.domain.participant.enums.ParticipantRole.PARENT
              and p.removedAt is null
            order by p.tutoring.id, p.id
            """)
    List<Participant> findActiveParents(@Param("tutoringIds") Collection<Long> tutoringIds);

    // 과외의 삭제되지 않은 학부모 · 학생 전체 (등록 순). 학생 상세 '받는 사람' 카드에 쓴다.
    List<Participant> findAllByTutoringIdAndRemovedAtIsNullOrderById(Long tutoringId);

    // 과외에 이 수신 상태인 학부모(삭제 안 됨)가 있는지. 시간 바꾸기 옵션의 초대 수락 여부(참고용, AGREED)에 쓴다.
    boolean existsByTutoringIdAndRoleAndNotificationConsentAndRemovedAtIsNull(
            Long tutoringId, ParticipantRole role, NotificationConsent notificationConsent);

    // 과외의 삭제되지 않은 참여자 중 그 역할 1명. 학생은 과외당 최대 1명이라 초대 페이지의 숙제 알림 동의 칸에 쓴다.
    Optional<Participant> findByTutoringIdAndRoleAndRemovedAtIsNull(Long tutoringId, ParticipantRole role);

    // 선생님의 모든 과외에서 삭제되지 않은 참여자 ID. 회원 탈퇴가 연락처 파기 · 링크 폐기 대상을 모을 때 쓴다.
    @Query("""
            select p.id from Participant p
            where p.tutoring.teacher.id = :teacherId and p.removedAt is null
            order by p.id
            """)
    List<Long> findActiveIdsByTeacherId(@Param("teacherId") Long teacherId);

    // 참여자 한 명의 값을 읽고 바꾸는 흐름을 한 번에 하나만 통과시킨다 (학부모 캘린더 구독 주소 발급).
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from Participant p where p.id = :id")
    Optional<Participant> findByIdForUpdate(@Param("id") Long id);

    // 과외의 이 역할 참여자를 잠그고 읽는다 (보호자 동의). 먼저 잠가야 동시에 온 두 번째 요청이 최신 값을 본다.
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from Participant p where p.tutoring.id = :tutoringId and p.role = :role and p.removedAt is null")
    Optional<Participant> findActiveByTutoringIdAndRoleForUpdate(@Param("tutoringId") Long tutoringId,
                                                                @Param("role") ParticipantRole role);

    // 초대 수락: PENDING일 때만 AGREED로 바꾼다. 벌크 UPDATE
    @Modifying
    @Query("""
            update Participant p
            set p.notificationConsent = com.sudam.domain.participant.enums.NotificationConsent.AGREED,
                p.notificationConsentAt = :now, p.updatedAt = :now
            where p.id = :participantId
              and p.notificationConsent = com.sudam.domain.participant.enums.NotificationConsent.PENDING
            """)
    int acceptInvite(@Param("participantId") Long participantId, @Param("now") LocalDateTime now);
}
