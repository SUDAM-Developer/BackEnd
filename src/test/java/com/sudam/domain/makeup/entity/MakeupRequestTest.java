package com.sudam.domain.makeup.entity;

import com.sudam.domain.makeup.enums.MakeupRequestStatus;
import com.sudam.domain.participant.entity.Participant;
import com.sudam.domain.session.entity.Session;
import com.sudam.global.exception.ProjectException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;

@DisplayName("MakeupRequest 후보 다시 보내기")
class MakeupRequestTest {

    private static final LocalDateTime FIRST_SENT_AT = LocalDateTime.of(2026, 10, 7, 9, 0);
    private static final LocalDateTime NOW = LocalDateTime.of(2026, 10, 10, 9, 0);
    // 처음 보낸 후보: 10/9 20:00 (NOW 기준 지남) · 10/12 20:00 (NOW 기준 남음)
    private static final MakeupCandidate PAST = candidate(LocalDate.of(2026, 10, 9));
    private static final MakeupCandidate OPEN = candidate(LocalDate.of(2026, 10, 12));
    private static final MakeupCandidate NEW = candidate(LocalDate.of(2026, 10, 15));

    @Test
    @DisplayName("다른 날짜 요청이면 새 후보 · 보낸 시각으로 바꾸고 SENT로 돌린다. 다른 날짜 요청 시각은 남긴다")
    void 다른_날짜_요청() {
        // given
        MakeupRequest request = MakeupRequest.send(mock(Session.class), List.of(OPEN), FIRST_SENT_AT);
        request.requestOtherDate(FIRST_SENT_AT.plusHours(1));

        // when
        request.resend(List.of(NEW), NOW);

        // then
        assertThat(request.getStatus()).isEqualTo(MakeupRequestStatus.SENT);
        assertThat(request.getCandidates()).containsExactly(NEW);
        assertThat(request.getCandidatesSentAt()).isEqualTo(NOW);
        assertThat(request.getOtherDateRequestedAt()).isEqualTo(FIRST_SENT_AT.plusHours(1));
    }

    @Test
    @DisplayName("선택 대기인데 후보가 모두 지났으면 새 후보로 바꾼다")
    void 후보_모두_만료() {
        // given
        MakeupRequest request = MakeupRequest.send(mock(Session.class), List.of(PAST), FIRST_SENT_AT);

        // when
        request.resend(List.of(NEW), NOW);

        // then
        assertThat(request.getCandidates()).containsExactly(NEW);
        assertThat(request.getCandidatesSentAt()).isEqualTo(NOW);
    }

    @Test
    @DisplayName("선택 대기인데 고를 수 있는 후보가 하나라도 남았으면 MAKEUP409_5이고 후보를 바꾸지 않는다")
    void 남은_후보_있음() {
        // given
        MakeupRequest request = MakeupRequest.send(mock(Session.class), List.of(PAST, OPEN), FIRST_SENT_AT);

        // when & then
        assertErrorCode(request, "MAKEUP409_5");
        assertThat(request.getCandidates()).containsExactly(PAST, OPEN);
    }

    @Test
    @DisplayName("날짜가 확정된 요청이면 MAKEUP409_4")
    void 확정된_요청() {
        // given
        MakeupRequest request = MakeupRequest.send(mock(Session.class), List.of(OPEN), FIRST_SENT_AT);
        request.select(mock(Participant.class), mock(Session.class), FIRST_SENT_AT.plusHours(1));

        // when & then
        assertErrorCode(request, "MAKEUP409_4");
    }

    private static void assertErrorCode(MakeupRequest request, String code) {
        assertThatThrownBy(() -> request.resend(List.of(NEW), NOW))
                .isInstanceOf(ProjectException.class)
                .extracting(e -> ((ProjectException) e).getErrorCode().getCode())
                .isEqualTo(code);
    }

    private static MakeupCandidate candidate(LocalDate date) {
        return new MakeupCandidate(date, LocalTime.of(20, 0), LocalTime.of(21, 30));
    }
}
