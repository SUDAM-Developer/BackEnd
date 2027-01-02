package com.sudam.domain.share.service;

import com.sudam.domain.participant.entity.Participant;
import com.sudam.domain.participant.enums.ParticipantRole;
import com.sudam.domain.share.entity.LinkShare;
import com.sudam.domain.share.enums.ShareKind;
import com.sudam.domain.share.enums.ShareSentVia;
import com.sudam.domain.share.enums.ShareSourceType;
import com.sudam.domain.share.enums.ShareStatus;
import com.sudam.domain.share.repository.LinkShareRepository;
import com.sudam.domain.share.service.message.ShareRecipientFinder;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 보낸 것이 확인된 공유를 SENT로 남기고, 선불 과외의 첫 교육비 안내는 '발송 전'으로 남긴다. 선생님 확인 API(리포트 발송 확인 · 입금 안내 다시 보내기 확인 · 시간 변경 반영)가
 * 원인 데이터를 바꾸는 같은 트랜잭션에서 부른다. 웹훅이 먼저 SENT로 바꿨으면 바꿀 행이 없다.
 */
@Service
@RequiredArgsConstructor
@Transactional(propagation = Propagation.MANDATORY)
public class LinkShareRecorder {

    private final LinkShareRepository linkShareRepository;

    /***
     * 함수 기능: 원인 데이터의 그 종류 REQUESTED 공유를 모두 SENT(MANUAL)로 바꾼다.
     *          공유 창을 열지 않고 확인만 눌렀으면 바꿀 행이 없다 (원인 데이터는 그대로 바뀐다).
     * @param kind       공유 종류 (같은 청구의 첫 안내와 다시 안내를 구분한다)
     * @param sourceType 원인 데이터 종류
     * @param sourceId   원인 데이터 ID
     * @param sentAt     보낸 것으로 확인한 시각
     * @return SENT로 바꾼 공유 수
     */
    public int markSentByTeacher(ShareKind kind, ShareSourceType sourceType, Long sourceId, LocalDateTime sentAt) {
        return linkShareRepository.markRequestedSent(kind, sourceType, sourceId, ShareStatus.SENT,
                ShareSentVia.MANUAL, sentAt);
    }

    /***
     * 함수 기능: 받는 사람이 회차 링크(근황 · 숙제)를 열었을 때 그 회차 공유에 처음 연 시각을 남긴다 (발송 기록 '확인함').
     *          카톡 없이 링크만 연 경우처럼 남길 공유가 없으면 아무것도 바꾸지 않는다.
     * @param kind          LESSON_UPDATE 또는 HOMEWORK
     * @param sessionId     연 회차
     * @param participantId 링크를 연 참여자
     * @param viewedAt      연 시각
     * @return 이번에 처음 연 것으로 남긴 공유 수
     */
    public int markSessionViewed(ShareKind kind, Long sessionId, Long participantId, LocalDateTime viewedAt) {
        return linkShareRepository.markViewed(kind, ShareSourceType.SESSION, sessionId, participantId, viewedAt);
    }

    /***
     * 함수 기능: 선불 과외를 만들 때 카톡을 받을 수 있는 학부모마다 첫 교육비 안내를 '발송 전'(REQUESTED)으로 남긴다 (3차 QA).
     *          공유 창을 닫아도 홈 '안 보낸 카톡'에서 다시 보낼 수 있게 한다. 공유 창을 열면 ShareService가 이 기록을 새 기록으로 바꾼다.
     * @param participants 과외를 만들 때 만든 참여자 (학생은 건너뛴다)
     * @param invoiceId    첫 청구 ID
     * @param requestedAt  과외를 만든 시각
     */
    public void requestFirstInvoice(List<Participant> participants, Long invoiceId, LocalDateTime requestedAt) {
        List<LinkShare> shares = participants.stream()
                .filter(participant -> participant.getRole() == ParticipantRole.PARENT)
                .filter(ShareRecipientFinder::canReceive)
                .map(parent -> LinkShare.request(parent, ShareKind.FIRST_INVOICE, ShareSourceType.INVOICE, invoiceId,
                        requestedAt))
                .toList();
        linkShareRepository.saveAll(shares);
    }
}
