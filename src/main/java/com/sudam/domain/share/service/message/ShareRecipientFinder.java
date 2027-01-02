package com.sudam.domain.share.service.message;

import com.sudam.domain.participant.entity.Participant;
import com.sudam.domain.participant.enums.NotificationConsent;
import com.sudam.domain.participant.enums.ParticipantRole;
import com.sudam.domain.participant.enums.ReceiveMethod;
import com.sudam.domain.participant.repository.ParticipantRepository;
import com.sudam.domain.share.exception.ShareException;
import com.sudam.domain.share.exception.code.ShareErrorCode;
import com.sudam.domain.tutoring.entity.Tutoring;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Objects;
import java.util.Set;

@Component
@RequiredArgsConstructor
public class ShareRecipientFinder {

    private final ParticipantRepository participantRepository;

    // 학부모만 받는 사람으로 찾는다. 학생도 받을 수 있는 종류(초대 · 숙제)만 역할을 넘기는 find를 쓴다.
    public Participant find(Tutoring tutoring, Long participantId) {
        return find(tutoring, participantId, Set.of(ParticipantRole.PARENT));
    }

    /***
     * 함수 기능: 그 과외의 삭제되지 않은 참여자 중 허용 역할이고 링크 토큰이 있으며 수신을 거부하지 않은 받는 사람을 찾는다.
     * @param tutoring      공유할 원인 데이터의 과외
     * @param participantId 받는 사람 (participants.id)
     * @param roles         받을 수 있는 역할
     * @return 받는 사람
     * @throws ShareException 없거나 남의 과외 참여자거나 허용 역할이 아니면 SHARE404_1, 수신을 거부했으면 SHARE409_1
     */
    public Participant find(Tutoring tutoring, Long participantId, Set<ParticipantRole> roles) {

        Participant recipient = participantRepository.findById(participantId)
                .filter(found -> Objects.equals(found.getTutoring().getId(), tutoring.getId()))
                .filter(found -> found.getRemovedAt() == null)
                .filter(found -> roles.contains(found.getRole()))
                .filter(found -> found.getLinkToken() != null)
                .orElseThrow(() -> new ShareException(ShareErrorCode.RECIPIENT_NOT_FOUND));

        if (!canReceive(recipient)) {
            throw new ShareException(ShareErrorCode.RECIPIENT_REJECTED);
        }

        return recipient;
    }

    // 카톡을 받을 수 있는 참여자인지: 삭제되지 않고 링크가 있으며, 받지 않기로 했거나 첫 입장에서 수신을 거부하지 않았다 (초대 수락 대기는 받을 수 있다).
    public static boolean canReceive(Participant participant) {
        return participant.getRemovedAt() == null
                && participant.getLinkToken() != null
                && participant.getReceiveMethod() != ReceiveMethod.NONE
                && participant.getNotificationConsent() != NotificationConsent.REJECTED;
    }

    // 선생님 본인 과외이고 삭제되지 않은 과외인지 확인한다.
    public static boolean isOwnedBy(Tutoring tutoring, Long teacherId) {
        return Objects.equals(tutoring.getTeacher().getId(), teacherId) && !tutoring.isDeleted();
    }
}
