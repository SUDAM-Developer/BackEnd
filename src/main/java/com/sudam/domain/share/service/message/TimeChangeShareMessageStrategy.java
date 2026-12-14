package com.sudam.domain.share.service.message;

import com.sudam.domain.participant.entity.Participant;
import com.sudam.domain.session.entity.SessionTimeChange;
import com.sudam.domain.session.exception.SessionException;
import com.sudam.domain.session.exception.code.SessionErrorCode;
import com.sudam.domain.session.repository.SessionTimeChangeRepository;
import com.sudam.domain.share.dto.request.CreateShareRequest;
import com.sudam.domain.share.enums.ShareKind;
import com.sudam.domain.share.enums.ShareSourceType;
import com.sudam.domain.share.service.ShareLinkFactory;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.time.format.TextStyle;
import java.util.Locale;
import java.util.Set;

// 수업 시간 변경(TIME_CHANGE): 시간 바꾸기 요청(REQUESTED)을 학부모에게 알린다 (5.2.4). 보낸 뒤 반영 API로 회차를 바꾼다.
@Component
@RequiredArgsConstructor
public class TimeChangeShareMessageStrategy implements ShareMessageStrategy {

    private static final String TIME_CHANGE_BUTTON = "일정 보기";
    private static final DateTimeFormatter HH_MM = DateTimeFormatter.ofPattern("HH:mm");

    private final SessionTimeChangeRepository timeChangeRepository;
    private final ShareRecipientFinder recipientFinder;
    private final ShareLinkFactory shareLinkFactory;

    @Override
    public Set<ShareKind> kinds() {
        return Set.of(ShareKind.TIME_CHANGE);
    }

    @Override
    public ShareDraft create(Long teacherId, CreateShareRequest request) {
        SessionTimeChange change = timeChangeRepository.findWithTutoringById(request.sourceId())
                .filter(found -> ShareRecipientFinder.isOwnedBy(found.getTutoring(), teacherId))
                .orElseThrow(() -> new SessionException(SessionErrorCode.TIME_CHANGE_NOT_FOUND));
        // 이미 반영했거나 다른 요청으로 대체된 것은 다시 알리지 않는다.
        if (!change.isRequested()) {
            throw new SessionException(SessionErrorCode.TIME_CHANGE_NOT_REQUESTED);
        }

        Participant recipient = recipientFinder.find(change.getTutoring(), request.participantId());
        return ShareDraft.builder()
                .recipient(recipient)
                .sourceType(ShareSourceType.TIME_CHANGE)
                .sourceId(change.getId())
                .url(shareLinkFactory.rootUrl(recipient.getLinkToken()))
                .title("수업 시간이 바뀌었어요")
                .description(description(change.getTargetDate(), change.getAfterStartTime()))
                .buttonTitle(TIME_CHANGE_BUTTON)
                .build();
    }

    // 예: 12월 18일 (금) 수업이 19:00 시작으로 바뀌었어요
    static String description(LocalDate date, LocalTime startTime) {
        return date.getMonthValue() + "월 " + date.getDayOfMonth() + "일 ("
                + date.getDayOfWeek().getDisplayName(TextStyle.SHORT, Locale.KOREAN) + ") 수업이 "
                + startTime.format(HH_MM) + " 시작으로 바뀌었어요";
    }
}
