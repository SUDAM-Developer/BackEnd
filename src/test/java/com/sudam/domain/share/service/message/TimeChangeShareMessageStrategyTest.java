package com.sudam.domain.share.service.message;

import com.sudam.domain.participant.entity.Participant;
import com.sudam.domain.payment.PaymentFixtures;
import com.sudam.domain.session.entity.SessionTimeChange;
import com.sudam.domain.session.enums.SessionStatus;
import com.sudam.domain.session.enums.SessionType;
import com.sudam.domain.session.exception.code.SessionErrorCode;
import com.sudam.domain.session.repository.SessionTimeChangeRepository;
import com.sudam.domain.session.service.LessonSlot;
import com.sudam.domain.share.dto.request.CreateShareRequest;
import com.sudam.domain.share.enums.ShareKind;
import com.sudam.domain.share.enums.ShareSourceType;
import com.sudam.domain.share.service.ShareLinkFactory;
import com.sudam.domain.tutoring.entity.Tutoring;
import com.sudam.domain.tutoring.entity.TutoringSchedule;
import com.sudam.domain.user.enums.Subject;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;

@ExtendWith(MockitoExtension.class)
@DisplayName("TimeChangeShareMessageStrategy 수업 시간 변경 카톡")
class TimeChangeShareMessageStrategyTest {

    private static final LocalDate DATE = LocalDate.of(2026, 12, 18);

    @Mock private SessionTimeChangeRepository timeChangeRepository;
    @Mock private ShareRecipientFinder recipientFinder;

    private TimeChangeShareMessageStrategy strategy;
    private Tutoring tutoring;
    private SessionTimeChange change;

    @BeforeEach
    void setUp() {
        strategy = new TimeChangeShareMessageStrategy(timeChangeRepository, recipientFinder,
                new ShareLinkFactory("https://sudam.app"));
        tutoring = Tutoring.builder().teacher(PaymentFixtures.teacher(1L, "한서윤")).subjects(List.of(Subject.ENGLISH))
                .studentName("윤서아").gradeLevel(8).gradeSchoolYear(2026).build();
        LessonSlot lesson = new LessonSlot(31L, null, 7L, DATE, DATE, LocalTime.of(18, 0), LocalTime.of(19, 30),
                SessionType.REGULAR, SessionStatus.SCHEDULED, null, null, false);
        change = SessionTimeChange.request(tutoring, lesson, mock(TutoringSchedule.class), null, LocalTime.of(19, 0),
                LocalTime.of(20, 30));
        ReflectionTestUtils.setField(change, "id", 90L);
        given(timeChangeRepository.findWithTutoringById(90L)).willReturn(Optional.of(change));
    }

    @Test
    @DisplayName("카드는 '수업 시간이 바뀌었어요' / 'O월 O일 (요일) 수업이 00:00 시작으로 바뀌었어요' / [일정 보기]다")
    void 카드() {
        // given
        Participant parent = mock(Participant.class);
        given(parent.getLinkToken()).willReturn("tok");
        given(recipientFinder.find(tutoring, 5L)).willReturn(parent);

        // when
        ShareDraft draft = strategy.create(1L, new CreateShareRequest(ShareKind.TIME_CHANGE, 90L, 5L));

        // then
        assertThat(draft.sourceType()).isEqualTo(ShareSourceType.TIME_CHANGE);
        assertThat(draft.sourceId()).isEqualTo(90L);
        assertThat(draft.title()).isEqualTo("수업 시간이 바뀌었어요");
        assertThat(draft.description()).isEqualTo("12월 18일 (금) 수업이 19:00 시작으로 바뀌었어요");
        assertThat(draft.buttonTitle()).isEqualTo("일정 보기");
        assertThat(draft.url()).startsWith("https://sudam.app/l/tok");
    }

    @Test
    @DisplayName("이미 반영했거나 대체된 요청은 SESSION409_7, 남의 요청은 SESSION404_2")
    void 처리됨_남의_요청() {
        // given
        change.cancel();

        // when & then
        assertThatThrownBy(() -> strategy.create(1L, new CreateShareRequest(ShareKind.TIME_CHANGE, 90L, 5L)))
                .extracting("errorCode").isEqualTo(SessionErrorCode.TIME_CHANGE_NOT_REQUESTED);
        assertThatThrownBy(() -> strategy.create(2L, new CreateShareRequest(ShareKind.TIME_CHANGE, 90L, 5L)))
                .extracting("errorCode").isEqualTo(SessionErrorCode.TIME_CHANGE_NOT_FOUND);
    }
}
