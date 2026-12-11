package com.sudam.domain.makeup.dto.response;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.sudam.domain.makeup.entity.MakeupCandidate;
import com.sudam.domain.makeup.entity.MakeupRequest;
import com.sudam.domain.makeup.enums.MakeupRequestStatus;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;
import java.util.stream.IntStream;

public record ParentMakeupResponse(
        LocalDate canceledDate,       // 휴강한 수업 날짜 (안내 문구)
        MakeupRequestStatus status,   // SENT · SELECTED · OTHER_DATE_REQUESTED. SELECTED면 '이미 일정 확정' 화면
        List<Candidate> candidates    // 선생님이 보낸 후보 1~3개
) {

    public record Candidate(
            int index,                                                                           // 후보 순번. 답변의 candidateIndex로 보낸다
            LocalDate date,                                                                      // 후보 날짜
            @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "HH:mm") LocalTime startTime, // 시작 시각
            @JsonProperty("isExpired") boolean isExpired                                         // 시작 시각이 지난 후보. 모두 true면 '후보날짜 만료' 화면
    ) {
    }

    public static ParentMakeupResponse of(MakeupRequest request, LocalDateTime now) {
        List<MakeupCandidate> candidates = request.getCandidates();
        return new ParentMakeupResponse(
                request.getCanceledSession().getSessionDate(),
                request.getStatus(),
                IntStream.range(0, candidates.size())
                        .mapToObj(i -> new Candidate(i, candidates.get(i).date(), candidates.get(i).startTime(),
                                candidates.get(i).isExpiredAt(now)))
                        .toList());
    }
}
