package com.sudam.domain.share.dto.response;

import com.sudam.domain.share.entity.LinkShare;
import com.sudam.domain.share.enums.ShareHistoryTab;
import lombok.Builder;
import org.springframework.data.domain.Page;

import java.util.List;

@Builder
public record ShareHistoryResponse(

        List<ShareHistoryItemResponse> items, // 이번 페이지 기록 (최신순)

        int page, // 페이지 번호 (0부터)

        int size, // 페이지 크기

        long totalCount, // 이 탭의 전체 건수

        boolean hasNext // 다음 페이지가 있는지
) {

    public static ShareHistoryResponse of(Page<LinkShare> found, ShareHistoryTab tab) {
        return ShareHistoryResponse.builder()
                .items(found.map(share -> ShareHistoryItemResponse.of(share, tab)).getContent())
                .page(found.getNumber())
                .size(found.getSize())
                .totalCount(found.getTotalElements())
                .hasNext(found.hasNext())
                .build();
    }
}
