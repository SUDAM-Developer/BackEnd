package com.sudam.domain.home.dto.response;

import com.sudam.domain.makeup.entity.MakeupRequest;
import com.sudam.domain.share.entity.LinkShare;
import com.sudam.domain.share.enums.ShareKind;
import lombok.Builder;

@Builder
public record HomeTodoResponse(
        long unrecordedSessionCount, // 미기록 수업: 최근 7일(오늘 포함) 정규 회차 중 기록 · 휴강하지 않은 것. 오늘 회차는 끝난 뒤부터
        long unsentShareCount, // 안 보낸 카톡: 공유 창만 열고 보내지 않은 공유(REQUESTED)
        UnsentShare oldestUnsentShare, // 가장 오래된 안 보낸 카톡. 0건이면 null
        long reportToSendCount, // 발송 대기 정산 리포트(GENERATED)
        long unpaidInvoiceCount, // 미입금: 입금 대기 · 일부 입금 · 확인 대기 청구
        long makeupReplyCount, // 보강 답변 확인: 다른 날짜 요청 · 후보 모두 지남 · 카톡 48시간 무응답
        MakeupReply oldestMakeupReply // 지금 후보를 보낸 시각이 가장 이른 건. 0건이면 null
) {

    // 공유 창을 다시 여는 POST /shares 값
    @Builder
    public record UnsentShare(
            Long shareId, // 공유 기록 ID
            ShareKind kind, // 공유 종류
            Long sourceId, // 원인 데이터 ID. 초대는 null
            Long participantId // 받는 사람. 상담 단계 수업 계획서는 null
    ) {

        public static UnsentShare from(LinkShare share) {
            Long participantId = share.getParticipant() == null ? null : share.getParticipant().getId();
            return UnsentShare.builder()
                    .shareId(share.getId())
                    .kind(share.getKind())
                    .sourceId(share.getSourceId())
                    .participantId(participantId)
                    .build();
        }
    }

    // 보강 후보 시트를 여는 값
    @Builder
    public record MakeupReply(
            Long makeupRequestId, // 보강 요청 ID. 후보 시트 · 다시 보내기
            Long tutoringId // 과외 ID. 다시 보내기 경로
    ) {

        public static MakeupReply from(MakeupRequest request) {
            return MakeupReply.builder()
                    .makeupRequestId(request.getId())
                    .tutoringId(request.getCanceledSession().getTutoring().getId())
                    .build();
        }
    }
}
