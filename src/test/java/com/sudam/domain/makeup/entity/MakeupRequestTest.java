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

@DisplayName("MakeupRequest 보강 답변 확인 · 후보 다시 보내기")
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
        request.resend(List.of(NEW), NOW, null);

        // then
        assertThat(request.getStatus()).isEqualTo(MakeupRequestStatus.SENT);
        assertThat(request.getCandidates()).containsExactly(NEW);
        assertThat(request.getCandidatesSentAt()).isEqualTo(NOW);
        assertThat(request.getOtherDateRequestedAt()).isEqualTo(FIRST_SENT_AT.plusHours(1));
    }

    @Test
    @DisplayName("선택 대기인데 후보가 모두 지났으면 카톡을 보낸 적이 없어도 새 후보로 바꾼다")
    void 후보_모두_만료() {
        // given
        MakeupRequest request = MakeupRequest.send(mock(Session.class), List.of(PAST), FIRST_SENT_AT);

        // when
        request.resend(List.of(NEW), NOW, null);

        // then
        assertThat(request.getCandidates()).containsExactly(NEW);
        assertThat(request.getCandidatesSentAt()).isEqualTo(NOW);
    }

    @Test
    @DisplayName("남은 후보가 있어도 지금 후보로 보낸 카톡이 48시간 지나면 새 후보로 바꾼다")
    void 카톡_48시간_무응답() {
        // given
        MakeupRequest request = MakeupRequest.send(mock(Session.class), List.of(PAST, OPEN), FIRST_SENT_AT);

        // when
        request.resend(List.of(NEW), NOW, FIRST_SENT_AT.plusMinutes(5));

        // then
        assertThat(request.getCandidates()).containsExactly(NEW);
    }

    @Test
    @DisplayName("남은 후보가 있고 카톡을 보낸 지 48시간이 안 됐으면 MAKEUP409_5이고 후보를 바꾸지 않는다")
    void 답_기다리는_중() {
        // given
        MakeupRequest request = MakeupRequest.send(mock(Session.class), List.of(PAST, OPEN), FIRST_SENT_AT);

        // when & then
        assertErrorCode(request, NOW.minusHours(47), "MAKEUP409_5");
        assertThat(request.getCandidates()).containsExactly(PAST, OPEN);
    }

    @Test
    @DisplayName("남은 후보가 있고 카톡을 보낸 적이 없으면 MAKEUP409_5")
    void 카톡_보낸_적_없음() {
        // given
        MakeupRequest request = MakeupRequest.send(mock(Session.class), List.of(OPEN), FIRST_SENT_AT);

        // when & then
        assertErrorCode(request, null, "MAKEUP409_5");
    }

    @Test
    @DisplayName("날짜가 확정된 요청이면 MAKEUP409_4")
    void 확정된_요청() {
        // given
        MakeupRequest request = MakeupRequest.send(mock(Session.class), List.of(OPEN), FIRST_SENT_AT);
        request.select(mock(Participant.class), mock(Session.class), FIRST_SENT_AT.plusHours(1));

        // when & then
        assertErrorCode(request, null, "MAKEUP409_4");
    }

    @Test
    @DisplayName("카톡을 보낸 지 딱 48시간이면 보강 답변 확인 대상이다")
    void 딱_48시간() {
        // given
        MakeupRequest request = MakeupRequest.send(mock(Session.class), List.of(OPEN), FIRST_SENT_AT);

        // when & then
        assertThat(request.needsReplyCheckAt(NOW, NOW.minusHours(48))).isTrue();
        assertThat(request.needsReplyCheckAt(NOW, NOW.minusHours(48).plusSeconds(1))).isFalse();
    }

    @Test
    @DisplayName("지금 후보를 보내기 전의 카톡은 48시간에 세지 않는다 (다시 보낸 직후)")
    void 다시_보내기_전_카톡() {
        // given: 처음 후보 카톡은 3일 전, 다른 날짜 요청 뒤 후보를 오늘 다시 보냄
        MakeupRequest request = MakeupRequest.send(mock(Session.class), List.of(OPEN), FIRST_SENT_AT);
        request.requestOtherDate(FIRST_SENT_AT.plusHours(1));
        request.resend(List.of(NEW), NOW, null);

        // when & then
        assertThat(request.needsReplyCheckAt(NOW.plusHours(1), FIRST_SENT_AT.plusMinutes(5))).isFalse();
    }

    private static void assertErrorCode(MakeupRequest request, LocalDateTime lastSharedAt, String code) {
        assertThatThrownBy(() -> request.resend(List.of(NEW), NOW, lastSharedAt))
                .isInstanceOf(ProjectException.class)
                .extracting(e -> ((ProjectException) e).getErrorCode().getCode())
                .isEqualTo(code);
    }

    private static MakeupCandidate candidate(LocalDate date) {
        return new MakeupCandidate(date, LocalTime.of(20, 0), LocalTime.of(21, 30));
    }
}
