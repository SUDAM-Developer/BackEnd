package com.sudam.domain.share.service.message;

import com.sudam.domain.participant.entity.Participant;
import com.sudam.domain.share.enums.ShareSourceType;

// 공유 기록을 남기고 응답을 만드는 데 필요한 값. 공유 기록 ID만 ShareService가 저장 후 채운다.
public record ShareDraft(
        Participant recipient, // 받는 사람
        ShareSourceType sourceType, // 원인 데이터 종류. 초대는 null
        Long sourceId, // 원인 데이터 ID. 초대는 null
        String url, // 받는 사람이 여는 링크
        String title, // 카카오톡 메시지 제목
        String description, // 카카오톡 메시지 설명
        String buttonTitle // 버튼 문구. 버튼이 없으면 null
) {
}
