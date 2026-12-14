package com.sudam.domain.share.dto.response;

import com.sudam.domain.participant.entity.Participant;
import com.sudam.domain.participant.enums.ParticipantLabel;
import com.sudam.domain.participant.enums.ParticipantRole;
import com.sudam.domain.share.entity.LinkShare;
import com.sudam.domain.share.enums.ShareChannel;
import com.sudam.domain.share.enums.ShareHistoryTab;
import com.sudam.domain.share.enums.ShareKind;
import com.sudam.domain.tutoring.entity.Tutoring;
import lombok.Builder;

import java.time.LocalDateTime;

@Builder
public record ShareHistoryItemResponse(

        Long shareId, // 공유 기록 ID

        ShareKind kind, // 공유 종류 ex) SETTLEMENT_REPORT → 정산 리포트 · 교육비 안내

        Long tutoringId, // 과외 ID

        String studentName, // 학생 이름

        ParticipantRole recipientRole, // 받는 사람 역할 PARENT · STUDENT

        ParticipantLabel recipientLabel, // 학부모 호칭 MOTHER · FATHER · GUARDIAN. 학생은 null

        ShareChannel channel, // KAKAO_SHARE(카톡 공유) · LINK_PAGE(링크 화면)

        LocalDateTime sharedAt // 보낸 시각. 발송 전 탭은 공유 창을 연 시각
) {

    // 상담 단계 수업 계획서(LESSON_PLAN)는 과외 · 받는 사람이 없어 그 칸을 null로 둔다.
    public static ShareHistoryItemResponse of(LinkShare share, ShareHistoryTab tab) {
        Tutoring tutoring = share.getTutoring();
        Participant recipient = share.getParticipant();
        return ShareHistoryItemResponse.builder()
                .shareId(share.getId())
                .kind(share.getKind())
                .tutoringId(tutoring != null ? tutoring.getId() : null)
                .studentName(tutoring != null ? tutoring.getStudentName() : null)
                .recipientRole(recipient != null ? recipient.getRole() : null)
                .recipientLabel(recipient != null ? recipient.getLabel() : null)
                .channel(share.getChannel())
                .sharedAt(tab == ShareHistoryTab.NOT_SENT ? share.getRequestedAt() : share.getSentAt())
                .build();
    }
}
