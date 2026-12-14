package com.sudam.domain.share.service;

import com.sudam.domain.participant.entity.Participant;
import com.sudam.domain.share.dto.request.CreateShareRequest;
import com.sudam.domain.share.dto.response.ShareResponse;
import com.sudam.domain.share.dto.response.ShareSentResponse;
import com.sudam.domain.share.entity.LinkShare;
import com.sudam.domain.share.enums.ShareKind;
import com.sudam.domain.share.enums.ShareSourceType;
import com.sudam.domain.share.exception.ShareException;
import com.sudam.domain.share.exception.code.ShareErrorCode;
import com.sudam.domain.share.repository.LinkShareRepository;
import com.sudam.domain.share.service.message.ShareDraft;
import com.sudam.domain.share.service.message.ShareMessageStrategy;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * 카카오톡 공유 정보를 만든다. 선생님이 공유 창을 열기 직전에 불러 메시지(링크 · 제목 · 설명 · 버튼)를 받고,
 * 공유 기록(link_shares)을 REQUESTED로 남긴다. 보낸 것은 원인 데이터의 확인 API(LinkShareRecorder)
 * 또는 [보냈어요](markSent)가 SENT로 바꾼다.
 */
@Service
@Transactional(readOnly = true)
public class ShareService {

    private final Map<ShareKind, ShareMessageStrategy> strategies = new EnumMap<>(ShareKind.class);
    private final LinkShareRepository linkShareRepository;
    private final Clock clock;

    public ShareService(List<ShareMessageStrategy> strategies, LinkShareRepository linkShareRepository, Clock clock) {
        // ShareKind 하나가 두 개 이상의 ShareMessageStrategy 구현체를 담당하면 에러 발생
        for (ShareMessageStrategy strategy : strategies) {
            for (ShareKind kind : strategy.kinds()) {
                if (this.strategies.put(kind, strategy) != null) {
                    throw new IllegalStateException("공유 종류 " + kind + "를 맡은 구현체가 둘 이상입니다.");
                }
            }
        }
        this.linkShareRepository = linkShareRepository;
        this.clock = clock;
    }

    /***
     * 함수 기능: 공유 종류에 맞는 메시지를 만들고 공유 기록을 REQUESTED로 남긴다.
     * @param teacherId 로그인한 선생님 (users.id)
     * @param request   종류 · 원인 ID · 받는 사람
     * @return 공유 기록 ID와 카카오톡 메시지
     */
    @Transactional
    public ShareResponse create(Long teacherId, CreateShareRequest request) {
        ShareMessageStrategy strategy = strategies.get(request.kind());

        // sourceId 누락(SHARE400_2)
        if (request.sourceId() == null && (strategy == null || strategy.requiresSourceId())) {
            throw new ShareException(ShareErrorCode.SOURCE_ID_REQUIRED);
        }
        // 지원하지 않는 종류(SHARE400_1)
        if (strategy == null) {
            throw new ShareException(ShareErrorCode.UNSUPPORTED_KIND);
        }

        // ShareKind에 맞는 메시지를 생성한다.
        ShareDraft draft = strategy.create(teacherId, request);
        LinkShare share = replaceRequested(draft.recipient(), request.kind(), draft.sourceType(), draft.sourceId());

        return ShareResponse.builder()
                .shareId(share.getId())
                .url(draft.url())
                .title(draft.title())
                .description(draft.description())
                .buttonTitle(draft.buttonTitle())
                .build();
    }

    /***
     * 함수 기능: 선생님이 공유 창에서 보낸 뒤 [보냈어요]를 누르면 그 공유 기록을 SENT(MANUAL)로 바꾼다.
     * @param teacherId 로그인한 선생님 (users.id)
     * @param shareId   공유 정보 생성 응답의 shareId
     * @return 공유 기록 ID · 상태 · 보낸 시각
     */
    @Transactional
    public ShareSentResponse markSent(Long teacherId, Long shareId) {
        LinkShare share = linkShareRepository.findByIdAndTeacherId(shareId, teacherId)
                .orElseThrow(() -> new ShareException(ShareErrorCode.SHARE_NOT_FOUND));
        share.markSentByTeacher(LocalDateTime.now(clock));
        return ShareSentResponse.from(share);
    }

    // 선생님이 '링크 복사' 버튼을 여러번 클릭 -> 같은 LinkShare가 여러번 생성 -> '안 보낸 카톡'에 같은 근황이 3건이 뜨게된다.
    // 이러한 상황을 막기 위해, 새 REQUESTED를 만들 때 같은 조건의 이전 REQUESTED는 DISMISSED로 바꿔 최신 1건만 남긴다.
    private LinkShare replaceRequested(Participant recipient, ShareKind kind, ShareSourceType sourceType, Long sourceId) {
        linkShareRepository.dismissRequested(kind, sourceType, sourceId, recipient.getId());
        return linkShareRepository.save(LinkShare.request(recipient, kind, sourceType, sourceId,
                LocalDateTime.now(clock)));
    }
}
