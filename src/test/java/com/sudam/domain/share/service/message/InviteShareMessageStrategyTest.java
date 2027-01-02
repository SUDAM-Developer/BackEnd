package com.sudam.domain.share.service.message;

import com.sudam.domain.participant.entity.Participant;
import com.sudam.domain.participant.enums.ParticipantRole;
import com.sudam.domain.participant.repository.ParticipantRepository;
import com.sudam.domain.payment.PaymentFixtures;
import com.sudam.domain.share.dto.request.CreateShareRequest;
import com.sudam.domain.share.enums.ShareKind;
import com.sudam.domain.share.exception.code.ShareErrorCode;
import com.sudam.domain.share.service.ShareLinkFactory;
import com.sudam.domain.tutoring.entity.Tutoring;
import com.sudam.domain.user.enums.Subject;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;

@ExtendWith(MockitoExtension.class)
@DisplayName("InviteShareMessageStrategy 과외 초대 · 초대 다시 카톡")
class InviteShareMessageStrategyTest {

    private static final Long TEACHER_ID = 1L;
    private static final Long STUDENT_PARTICIPANT_ID = 7L;
    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-12-01T01:00:00Z"), ZoneId.of("Asia/Seoul"));

    @Mock private ParticipantRepository participantRepository;
    @Mock private ShareRecipientFinder recipientFinder;

    private InviteShareMessageStrategy strategy;
    private Participant student;

    @BeforeEach
    void setUp() {
        strategy = new InviteShareMessageStrategy(participantRepository, recipientFinder,
                new ShareLinkFactory("https://sudam.app"), CLOCK);
        // 중1(7)은 보호자 동의가 필요한 만 14세 미만 학생이다.
        Tutoring tutoring = Tutoring.builder().teacher(PaymentFixtures.teacher(TEACHER_ID, "한서윤"))
                .subjects(List.of(Subject.MATH)).studentName("박도윤").gradeLevel(7).gradeSchoolYear(2026).build();
        student = mock(Participant.class);
        given(student.getTutoring()).willReturn(tutoring);
        given(student.getRole()).willReturn(ParticipantRole.STUDENT);
        given(participantRepository.findById(STUDENT_PARTICIPANT_ID)).willReturn(Optional.of(student));
        given(recipientFinder.find(tutoring, STUDENT_PARTICIPANT_ID,
                Set.of(ParticipantRole.PARENT, ParticipantRole.STUDENT))).willReturn(student);
    }

    @Test
    @DisplayName("만 14세 미만 학생도 보호자 동의 후에는 학생 링크(/s/{token})로 초대를 다시 보낸다")
    void 보호자_동의_후_학생_초대() {
        // given
        given(student.getGuardianConsentAt()).willReturn(LocalDateTime.of(2026, 11, 20, 10, 0));
        given(student.getLinkToken()).willReturn("tok");

        // when
        ShareDraft draft = strategy.create(TEACHER_ID,
                new CreateShareRequest(ShareKind.INVITE_RESEND, null, STUDENT_PARTICIPANT_ID));

        // then
        assertThat(draft.recipient()).isSameAs(student);
        assertThat(draft.url()).isEqualTo("https://sudam.app/s/tok");
        assertThat(draft.buttonTitle()).isEqualTo("수업 보기");
    }

    @Test
    @DisplayName("만 14세 미만 학생이 보호자 동의 전이면 SHARE409_6")
    void 보호자_동의_전_학생_초대() {
        // given
        given(student.getGuardianConsentAt()).willReturn(null);

        // when & then
        assertThatThrownBy(() -> strategy.create(TEACHER_ID,
                new CreateShareRequest(ShareKind.INVITE_RESEND, null, STUDENT_PARTICIPANT_ID)))
                .extracting("errorCode").isEqualTo(ShareErrorCode.STUDENT_INVITE_BLOCKED);
    }
}
