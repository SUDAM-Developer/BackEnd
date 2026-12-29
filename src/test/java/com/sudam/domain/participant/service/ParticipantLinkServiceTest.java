package com.sudam.domain.participant.service;

import com.sudam.domain.participant.entity.Participant;
import com.sudam.domain.participant.enums.ParticipantLabel;
import com.sudam.domain.participant.exception.ParticipantException;
import com.sudam.domain.participant.repository.ParticipantRepository;
import com.sudam.domain.payment.PaymentFixtures;
import com.sudam.domain.push.service.PushNotificationService;
import com.sudam.domain.share.entity.LinkShare;
import com.sudam.domain.share.enums.ShareChannel;
import com.sudam.domain.share.enums.ShareKind;
import com.sudam.domain.share.enums.ShareSentVia;
import com.sudam.domain.share.enums.ShareStatus;
import com.sudam.domain.share.repository.LinkShareRepository;
import com.sudam.domain.tutoring.entity.Tutoring;
import com.sudam.domain.user.entity.TeacherProfile;
import com.sudam.domain.user.enums.Subject;
import com.sudam.global.exception.ProjectException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.never;

@ExtendWith(MockitoExtension.class)
@DisplayName("ParticipantLinkService 링크 토큰으로 학부모 찾기 · 초대 수락")
class ParticipantLinkServiceTest {

    private static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");
    private static final LocalDateTime NOW = LocalDateTime.of(2026, 11, 18, 21, 0);
    private static final String TOKEN = "link-token";
    private static final Long PARENT_ID = 31L;
    private static final Long TEACHER_ID = 1L;

    @Mock
    private ParticipantRepository participantRepository;

    @Mock
    private LinkShareRepository linkShareRepository;

    @Mock
    private PushNotificationService pushNotificationService;

    private ParticipantLinkService participantLinkService;
    private TeacherProfile teacher;
    private Tutoring tutoring;

    @BeforeEach
    void setUp() {
        participantLinkService = new ParticipantLinkService(participantRepository, linkShareRepository,
                pushNotificationService, Clock.fixed(NOW.atZone(SEOUL).toInstant(), SEOUL));
        teacher = PaymentFixtures.teacher(TEACHER_ID, "한서윤");
        tutoring = Tutoring.builder().teacher(teacher).subjects(List.of(Subject.ENGLISH)).studentName("윤서아")
                .gradeLevel(9).gradeSchoolYear(2026).build();
        ReflectionTestUtils.setField(tutoring, "id", 10L);
    }

    @Test
    @DisplayName("진행 중 과외(만료 없음)의 학부모 토큰이면 그 학부모를 돌려준다")
    void 유효한_학부모_링크() {
        // given
        Participant parent = parent();
        given(participantRepository.findWithTutoringByLinkToken(TOKEN)).willReturn(Optional.of(parent));

        // when & then
        assertThat(participantLinkService.resolveParent(TOKEN)).isSameAs(parent);
    }

    @Test
    @DisplayName("만료 시각 전이면 열린다")
    void 만료_전() {
        // given
        Participant parent = parent();
        ReflectionTestUtils.setField(parent, "linkExpiresAt", NOW.plusMinutes(1));
        given(participantRepository.findWithTutoringByLinkToken(TOKEN)).willReturn(Optional.of(parent));

        // when & then
        assertThat(participantLinkService.resolveParent(TOKEN)).isSameAs(parent);
    }

    @Test
    @DisplayName("없는 토큰이면 PARTICIPANT404_1")
    void 없는_토큰() {
        // given
        given(participantRepository.findWithTutoringByLinkToken(TOKEN)).willReturn(Optional.empty());

        // when & then
        assertLinkNotFound();
    }

    @Test
    @DisplayName("만료 시각이 지났으면 PARTICIPANT404_1")
    void 만료된_링크() {
        // given
        Participant parent = parent();
        ReflectionTestUtils.setField(parent, "linkExpiresAt", NOW);
        given(participantRepository.findWithTutoringByLinkToken(TOKEN)).willReturn(Optional.of(parent));

        // when & then
        assertLinkNotFound();
    }

    @Test
    @DisplayName("삭제된 참여자면 PARTICIPANT404_1")
    void 삭제된_참여자() {
        // given
        Participant parent = parent();
        ReflectionTestUtils.setField(parent, "removedAt", NOW.minusDays(1));
        given(participantRepository.findWithTutoringByLinkToken(TOKEN)).willReturn(Optional.of(parent));

        // when & then
        assertLinkNotFound();
    }

    @Test
    @DisplayName("삭제된 과외의 링크면 PARTICIPANT404_1")
    void 삭제된_과외() {
        // given
        Participant parent = parent();
        ReflectionTestUtils.setField(tutoring, "deletedAt", NOW.minusDays(1));
        given(participantRepository.findWithTutoringByLinkToken(TOKEN)).willReturn(Optional.of(parent));

        // when & then
        assertLinkNotFound();
    }

    @Test
    @DisplayName("선생님이 탈퇴한 과외의 링크면 PARTICIPANT404_1 (탈퇴 전 데이터가 남아 있어도 닫는다)")
    void 탈퇴한_선생님() {
        // given
        Participant parent = parent();
        teacher.getUser().withdraw();
        given(participantRepository.findWithTutoringByLinkToken(TOKEN)).willReturn(Optional.of(parent));

        // when & then
        assertLinkNotFound();
    }

    @Test
    @DisplayName("학생 링크면 PARTICIPANT404_1 (리포트는 학부모에게 보낸다)")
    void 학생_링크() {
        // given
        Participant student = Participant.createStudent(tutoring, null);
        student.issueLinkToken(TOKEN, NOW);
        given(participantRepository.findWithTutoringByLinkToken(TOKEN)).willReturn(Optional.of(student));

        // when & then
        assertLinkNotFound();
    }

    @Test
    @DisplayName("학생 링크 토큰이면 resolveStudent가 그 학생을 돌려준다")
    void 유효한_학생_링크() {
        // given
        Participant student = Participant.createStudent(tutoring, "01000000003");
        student.issueLinkToken(TOKEN, NOW);
        given(participantRepository.findWithTutoringByLinkToken(TOKEN)).willReturn(Optional.of(student));

        // when & then
        assertThat(participantLinkService.resolveStudent(TOKEN)).isSameAs(student);
    }

    @Test
    @DisplayName("학부모 토큰으로 resolveStudent를 부르면 PARTICIPANT404_1")
    void 학생_링크에_학부모_토큰() {
        // given
        given(participantRepository.findWithTutoringByLinkToken(TOKEN)).willReturn(Optional.of(parent()));

        // when & then
        assertThatThrownBy(() -> participantLinkService.resolveStudent(TOKEN))
                .isInstanceOf(ParticipantException.class)
                .extracting(e -> ((ProjectException) e).getErrorCode().getCode())
                .isEqualTo("PARTICIPANT404_1");
    }

    @Test
    @DisplayName("만료된 학생 링크면 PARTICIPANT404_1 (열림 기준은 학부모와 같다)")
    void 만료된_학생_링크() {
        // given
        Participant student = Participant.createStudent(tutoring, "01000000003");
        student.issueLinkToken(TOKEN, NOW.minusDays(30));
        ReflectionTestUtils.setField(student, "linkExpiresAt", NOW);
        given(participantRepository.findWithTutoringByLinkToken(TOKEN)).willReturn(Optional.of(student));

        // when & then
        assertThatThrownBy(() -> participantLinkService.resolveStudent(TOKEN))
                .isInstanceOf(ParticipantException.class)
                .extracting(e -> ((ProjectException) e).getErrorCode().getCode())
                .isEqualTo("PARTICIPANT404_1");
    }

    @Test
    @DisplayName("처음 수락하면(PENDING이 바뀜) 발송 기록에 초대 수락(링크 화면 · 열람 · 서버 기록)을 1건 남기고 선생님께 푸시를 보낸다")
    void 첫_초대_수락() {
        // given
        Participant parent = parent();
        ReflectionTestUtils.setField(parent, "id", PARENT_ID);
        given(participantRepository.acceptInvite(PARENT_ID, NOW)).willReturn(1);

        // when
        participantLinkService.acceptInvite(parent);

        // then
        ArgumentCaptor<LinkShare> captor = ArgumentCaptor.forClass(LinkShare.class);
        then(linkShareRepository).should().save(captor.capture());
        LinkShare share = captor.getValue();
        assertThat(share.getParticipant()).isSameAs(parent);
        assertThat(share.getKind()).isEqualTo(ShareKind.INVITE_ACCEPTED);
        assertThat(share.getChannel()).isEqualTo(ShareChannel.LINK_PAGE);
        assertThat(share.getStatus()).isEqualTo(ShareStatus.VIEWED);
        assertThat(share.getSentVia()).isEqualTo(ShareSentVia.SYSTEM);
        assertThat(share.getSentAt()).isEqualTo(NOW);
        then(pushNotificationService).should().inviteAccepted(TEACHER_ID, 10L, "윤서아", ParticipantLabel.MOTHER);
    }

    @Test
    @DisplayName("학생이 처음 수락하면 호칭 없이 학생 문구로 선생님께 푸시를 보낸다")
    void 학생_첫_수락() {
        // given
        Participant student = Participant.createStudent(tutoring, "01000000003");
        ReflectionTestUtils.setField(student, "id", 41L);
        given(participantRepository.acceptInvite(41L, NOW)).willReturn(1);

        // when
        participantLinkService.acceptInvite(student);

        // then
        then(pushNotificationService).should().studentInviteAccepted(TEACHER_ID, 10L, "윤서아");
        then(pushNotificationService).should(never()).inviteAccepted(any(), any(), any(), any());
    }

    @Test
    @DisplayName("만 14세 미만(중2 이하) 학생은 보호자 동의가 없으면 링크를 열어도 수락하지 않는다 (동의 철회 뒤 재수락 방지)")
    void 만_14세_미만_학생은_보호자_동의_없으면_수락_안_함() {
        // given
        Tutoring underFourteen = Tutoring.builder().teacher(teacher).subjects(List.of(Subject.ENGLISH))
                .studentName("윤서아").gradeLevel(8).gradeSchoolYear(2026).build();
        Participant student = Participant.createStudent(underFourteen, "01000000003");
        ReflectionTestUtils.setField(student, "id", 41L);

        // when
        participantLinkService.acceptInvite(student);

        // then
        then(participantRepository).should(never()).acceptInvite(any(), any());
        then(linkShareRepository).should(never()).save(any());
        then(pushNotificationService).should(never()).studentInviteAccepted(any(), any(), any());
    }

    @Test
    @DisplayName("만 14세 미만 학생도 보호자 동의가 있으면 링크를 열 때 수락한다")
    void 만_14세_미만_학생은_보호자_동의_있으면_수락() {
        // given
        Tutoring underFourteen = Tutoring.builder().teacher(teacher).subjects(List.of(Subject.ENGLISH))
                .studentName("윤서아").gradeLevel(8).gradeSchoolYear(2026).build();
        ReflectionTestUtils.setField(underFourteen, "id", 11L);
        Participant student = Participant.createStudent(underFourteen, "01000000003");
        ReflectionTestUtils.setField(student, "id", 41L);
        ReflectionTestUtils.setField(student, "guardianConsentAt", NOW.minusDays(1));
        given(participantRepository.acceptInvite(41L, NOW)).willReturn(1);

        // when
        participantLinkService.acceptInvite(student);

        // then
        then(pushNotificationService).should().studentInviteAccepted(TEACHER_ID, 11L, "윤서아");
    }

    @Test
    @DisplayName("바뀐 행이 없으면(이미 수락 · 거부, 동시 요청의 두 번째) 기록 · 푸시를 남기지 않는다")
    void 이미_처리된_초대() {
        // given
        Participant parent = parent();
        ReflectionTestUtils.setField(parent, "id", PARENT_ID);
        given(participantRepository.acceptInvite(PARENT_ID, NOW)).willReturn(0);

        // when
        participantLinkService.acceptInvite(parent);

        // then
        then(linkShareRepository).should(never()).save(any());
        then(pushNotificationService).should(never()).inviteAccepted(any(), any(), any(), any());
    }

    private Participant parent() {
        Participant parent = Participant.createParent(tutoring, ParticipantLabel.MOTHER, "01000000002");
        parent.issueLinkToken(TOKEN, NOW.minusDays(30));
        return parent;
    }

    private void assertLinkNotFound() {
        assertThatThrownBy(() -> participantLinkService.resolveParent(TOKEN))
                .isInstanceOf(ParticipantException.class)
                .extracting(e -> ((ProjectException) e).getErrorCode().getCode())
                .isEqualTo("PARTICIPANT404_1");
    }
}
