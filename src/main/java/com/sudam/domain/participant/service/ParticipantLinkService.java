package com.sudam.domain.participant.service;

import com.sudam.domain.participant.entity.Participant;
import com.sudam.domain.participant.enums.ParticipantRole;
import com.sudam.domain.participant.exception.ParticipantException;
import com.sudam.domain.participant.exception.code.ParticipantErrorCode;
import com.sudam.domain.participant.repository.ParticipantRepository;
import com.sudam.domain.share.entity.LinkShare;
import com.sudam.domain.share.repository.LinkShareRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;

/**
 * 링크 토큰으로 참여자를 찾는다 (ERD 9.1.1 링크 열기 순서의 앞부분). 링크 토큰이 곧 열쇠라 로그인 없이 쓴다.
 * 링크를 처음 열면 초대 수락으로 본다 (Hi-fi L-07: 링크를 연 순간 초대 수락). 없는 토큰 반복 요청 제한은 아직 하지 않는다.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ParticipantLinkService {

    private final ParticipantRepository participantRepository;
    private final LinkShareRepository linkShareRepository;
    private final Clock clock;

    /***
     * 함수 기능: 링크 토큰으로 학부모 참여자를 찾는다. 과외 · 선생님을 함께 가져온다.
     * @param linkToken 링크 토큰 원문
     * @return 링크가 유효한 학부모
     * @throws ParticipantException 없는 토큰, 삭제된 참여자 · 과외, 만료된 링크, 학부모가 아니면 PARTICIPANT404_1
     */
    public Participant resolveParent(String linkToken) {
        LocalDateTime now = LocalDateTime.now(clock);
        return participantRepository.findWithTutoringByLinkToken(linkToken)
                .filter(participant -> participant.getRemovedAt() == null)
                .filter(participant -> !participant.getTutoring().isDeleted())
                // 진행 중인 과외는 만료가 없고(NULL), 수업을 마치면 종료일 + 30일까지만 열린다.
                .filter(participant -> participant.getLinkExpiresAt() == null
                        || participant.getLinkExpiresAt().isAfter(now))
                .filter(participant -> participant.getRole() == ParticipantRole.PARENT)
                .orElseThrow(() -> new ParticipantException(ParticipantErrorCode.LINK_NOT_FOUND));
    }

    /***
     * 함수 기능: 학부모가 링크를 처음 열면 초대 수락(AGREED)으로 바꾸고 발송 기록에 '초대 수락'을 남긴다.
     *          링크 조회 API가 resolveParent 다음에 호출한다. 이미 수락했거나 거부(REJECTED)면 아무것도 하지 않는다.
     * @param parent resolveParent로 찾은 학부모
     */
    @Transactional
    public void acceptInvite(Participant parent) {
        LocalDateTime now = LocalDateTime.now(clock);
        // 바뀐 행이 있을 때만 첫 수락이다. 동시에 열려도 한 요청만 1행을 바꾸므로 기록은 1건만 남는다.
        if (participantRepository.acceptInvite(parent.getId(), now) == 1) {
            linkShareRepository.save(LinkShare.inviteAccepted(parent, now));
        }
    }
}
