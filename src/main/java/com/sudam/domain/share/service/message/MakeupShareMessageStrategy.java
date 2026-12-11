package com.sudam.domain.share.service.message;

import com.sudam.domain.makeup.entity.MakeupRequest;
import com.sudam.domain.makeup.exception.MakeupException;
import com.sudam.domain.makeup.exception.code.MakeupErrorCode;
import com.sudam.domain.makeup.repository.MakeupRequestRepository;
import com.sudam.domain.participant.entity.Participant;
import com.sudam.domain.session.entity.Session;
import com.sudam.domain.share.dto.request.CreateShareRequest;
import com.sudam.domain.share.enums.ShareKind;
import com.sudam.domain.share.enums.ShareSourceType;
import com.sudam.domain.share.service.ShareLinkFactory;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.format.TextStyle;
import java.util.Locale;
import java.util.Set;

// 보강 날짜 선택(MAKEUP): 휴강한 회차 날짜로 학부모에게 보강 날짜를 묻는다.
@Component
@RequiredArgsConstructor
public class MakeupShareMessageStrategy implements ShareMessageStrategy {

    private static final String MAKEUP_BUTTON = "날짜 고르기";

    private final MakeupRequestRepository makeupRequestRepository;
    private final ShareRecipientFinder recipientFinder;
    private final ShareLinkFactory shareLinkFactory;

    @Override
    public Set<ShareKind> kinds() {
        return Set.of(ShareKind.MAKEUP);
    }

    @Override
    public ShareDraft create(Long teacherId, CreateShareRequest request) {
        MakeupRequest makeupRequest = makeupRequestRepository.findWithTutoringById(request.sourceId())
                .filter(found -> ShareRecipientFinder.isOwnedBy(found.getCanceledSession().getTutoring(), teacherId))
                .orElseThrow(() -> new MakeupException(MakeupErrorCode.MAKEUP_REQUEST_NOT_FOUND));

        Session canceledSession = makeupRequest.getCanceledSession();
        Participant recipient = recipientFinder.find(canceledSession.getTutoring(), request.participantId());

        return ShareDraft.builder()
                .recipient(recipient)
                .sourceType(ShareSourceType.MAKEUP_REQUEST)
                .sourceId(makeupRequest.getId())
                .url(shareLinkFactory.makeupUrl(recipient.getLinkToken(), makeupRequest.getId()))
                .title("보강 날짜를 골라주세요")
                .description(koreanDate(canceledSession.getSessionDate())
                        + " 수업이 선생님 사정으로 휴강되었습니다. 편한 보강 날짜를 선택해주세요.")
                .buttonTitle(MAKEUP_BUTTON)
                .build();
    }

    // 예: 12월 20일 (일)
    private static String koreanDate(LocalDate date) {
        return date.getMonthValue() + "월 " + date.getDayOfMonth() + "일 ("
                + date.getDayOfWeek().getDisplayName(TextStyle.SHORT, Locale.KOREAN) + ")";
    }
}
