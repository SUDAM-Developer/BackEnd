package com.sudam.domain.share.service;

import com.sudam.domain.report.service.ReportSendService;
import com.sudam.domain.session.service.SessionTimeChangeService;
import com.sudam.domain.share.dto.request.KakaoShareWebhookRequest;
import com.sudam.domain.share.enums.ShareKind;
import com.sudam.domain.share.exception.ShareException;
import com.sudam.domain.share.exception.code.ShareErrorCode;
import com.sudam.domain.share.repository.LinkShareRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Clock;
import java.time.LocalDateTime;

@Slf4j
@Service
@Transactional(readOnly = true)
public class ShareWebhookService {

    private static final String KAKAO_AK_PREFIX = "KakaoAK ";

    private final LinkShareRepository linkShareRepository;
    private final ReportSendService reportSendService;
    private final SessionTimeChangeService timeChangeService;
    private final Clock clock;
    private final String kakaoAdminKey;

    public ShareWebhookService(LinkShareRepository linkShareRepository, ReportSendService reportSendService,
                               SessionTimeChangeService timeChangeService, Clock clock,
                               @Value("${sudam.kakao.admin-key}") String kakaoAdminKey) {
        this.linkShareRepository = linkShareRepository;
        this.reportSendService = reportSendService;
        this.timeChangeService = timeChangeService;
        this.clock = clock;
        this.kakaoAdminKey = kakaoAdminKey;
    }

    /***
     * 함수 기능: 어드민 키를 확인하고 웹훅의 공유 기록을 SENT(WEBHOOK)로 바꾼다. 정산 리포트 공유면 리포트도 SENT로 바꾼다.
     * @param authorization Authorization 헤더 (KakaoAK {대표 어드민 키})
     * @param request       웹훅 본문
     */
    @Transactional
    public void receive(String authorization, KakaoShareWebhookRequest request) {
        verifyAdminKey(authorization);
        if (request.shareId() == null) {
            log.warn("[카카오 공유 웹훅] shareId 없음, chatType={}", request.chatType());
            return;
        }
        LocalDateTime now = LocalDateTime.now(clock);
        linkShareRepository.findById(request.shareId())
                .ifPresentOrElse(share -> {
                            // 정산 리포트는 전달이 곧 발송이라 리포트도 SENT로 바꾼다.
                            if (share.getKind() == ShareKind.SETTLEMENT_REPORT) {
                                reportSendService.markSentByWebhook(share.getSourceId(), now);
                            }
                            share.markSentByWebhook(request.chatType(), request.hashChatId(), now);
                            // 시간 변경도 보낸 것이 확인되면 회차에 반영한다 ([보냈어요]를 누르지 않아도 기록과 일정이 어긋나지 않게).
                            if (share.getKind() == ShareKind.TIME_CHANGE) {
                                timeChangeService.applyBySent(share.getSourceId());
                            }
                            // 카카오가 부르는 요청이라 userId가 없어 shareId가 유일한 단서다. 채팅방 해시값은 남기지 않는다.
                            log.info("[카카오 공유 웹훅] 발송 확인 shareId={}, chatType={}", request.shareId(), request.chatType());
                        },
                () -> log.warn("[카카오 공유 웹훅] 없는 공유 기록, shareId={}", request.shareId()));
    }

    // 전달받은 Kakao AK를 검증한다.
    private void verifyAdminKey(String authorization) {
        if (kakaoAdminKey.isBlank()) {
            log.warn("[카카오 공유 웹훅] 어드민 키가 설정되지 않아 거절");
            throw new ShareException(ShareErrorCode.WEBHOOK_UNAUTHORIZED);
        }
        byte[] expected = (KAKAO_AK_PREFIX + kakaoAdminKey).getBytes(StandardCharsets.UTF_8);
        // String.equals()는 앞에서부터 시작하여 글자가 다르면 멈추기에, 응답 시간으로 키가 추측될 수 있다.
        // MessageDigest.isEqual()를 통해 항상 끝까지 비교한다.
        if (authorization == null || !MessageDigest.isEqual(expected, authorization.getBytes(StandardCharsets.UTF_8))) {
            throw new ShareException(ShareErrorCode.WEBHOOK_UNAUTHORIZED);
        }
    }
}
