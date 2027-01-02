package com.sudam.domain.tutoring.service;

import com.sudam.domain.participant.entity.Participant;
import com.sudam.domain.participant.enums.NotificationConsent;
import com.sudam.domain.participant.enums.ParticipantLabel;
import com.sudam.domain.participant.repository.ParticipantRepository;
import com.sudam.domain.participant.service.LinkTokenGenerator;
import com.sudam.domain.payment.PaymentFixtures;
import com.sudam.domain.schedule.service.CalendarSubscriptionService;
import com.sudam.domain.tutoring.dto.response.StudentPhoneResponse;
import com.sudam.domain.tutoring.entity.Tutoring;
import com.sudam.domain.tutoring.repository.TutoringRepository;
import com.sudam.domain.user.enums.Subject;
import com.sudam.global.exception.ProjectException;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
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
@DisplayName("TutoringParticipantService 받는 사람 링크 끄기 · 다시 발급 · 학생 · 학부모 번호")
class TutoringParticipantServiceTest {

    private static final Long TEACHER_ID = 1L;
    private static final Long TUTORING_ID = 31L;
    private static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");
    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 1, 20, 0);
    private static final String PARENT_PHONE = "01000000002";

    @Mock private TutoringRepository tutoringRepository;
    @Mock private ParticipantRepository participantRepository;
    @Mock private LinkTokenGenerator linkTokenGenerator;
    @Mock private CalendarSubscriptionService calendarSubscriptionService;

    private TutoringParticipantService service;
    private Tutoring tutoring;
    private Participant parent;

    @BeforeEach
    void setUp() {
        service = new TutoringParticipantService(tutoringRepository, participantRepository, linkTokenGenerator,
                calendarSubscriptionService, Clock.fixed(NOW.atZone(SEOUL).toInstant(), SEOUL));
        tutoring = Tutoring.builder().teacher(PaymentFixtures.teacher(TEACHER_ID, "한서윤"))
                .subjects(List.of(Subject.ENGLISH)).studentName("윤서아").gradeLevel(10).gradeSchoolYear(2026).build();
        ReflectionTestUtils.setField(tutoring, "id", TUTORING_ID);
        parent = Participant.createParent(tutoring, ParticipantLabel.MOTHER, PARENT_PHONE);
        parent.issueLinkToken("parent-token", NOW.minusDays(3));
        ReflectionTestUtils.setField(parent, "id", 41L);
    }

    @Test
    @DisplayName("이 과외의 받는 사람이면 링크 토큰과 캘린더 구독 주소를 폐기한다")
    void 링크_끄기() {
        // given
        given(tutoringRepository.findById(TUTORING_ID)).willReturn(Optional.of(tutoring));
        given(participantRepository.findById(41L)).willReturn(Optional.of(parent));

        // when
        service.revokeLink(TEACHER_ID, TUTORING_ID, 41L);

        // then
        assertThat(parent.getLinkToken()).isNull();
        then(calendarSubscriptionService).should().revokeForParticipant(41L);
    }

    @Test
    @DisplayName("다른 과외의 받는 사람이면 TUTORING404_4, 남의 과외면 TUTORING404_2이고 링크는 그대로다")
    void 링크_끄기_대상_아님() {
        // given
        given(tutoringRepository.findById(TUTORING_ID)).willReturn(Optional.of(tutoring));
        given(tutoringRepository.findById(32L)).willReturn(Optional.of(tutoring));
        given(participantRepository.findById(41L)).willReturn(Optional.of(parent));

        // when & then
        assertErrorCode(() -> service.revokeLink(TEACHER_ID, 32L, 41L), "TUTORING404_4");
        assertErrorCode(() -> service.revokeLink(2L, TUTORING_ID, 41L), "TUTORING404_2");
        assertThat(parent.getLinkToken()).isEqualTo("parent-token");
        then(calendarSubscriptionService).should(never()).revokeForParticipant(any());
    }

    @Test
    @DisplayName("끈 링크를 다시 발급하면 새 토큰 · 발급 시각만 바뀌고 초대 수락 상태는 그대로다")
    void 링크_다시_발급() {
        // given
        ReflectionTestUtils.setField(parent, "notificationConsent", NotificationConsent.AGREED);
        parent.revokeLinkToken();
        given(tutoringRepository.findById(TUTORING_ID)).willReturn(Optional.of(tutoring));
        given(participantRepository.findByIdForUpdate(41L)).willReturn(Optional.of(parent));
        given(linkTokenGenerator.generate()).willReturn("new-parent-token");

        // when
        service.reissueLink(TEACHER_ID, TUTORING_ID, 41L);

        // then
        assertThat(parent.getLinkToken()).isEqualTo("new-parent-token");
        assertThat(parent.getLinkIssuedAt()).isEqualTo(NOW);
        assertThat(parent.getNotificationConsent()).isEqualTo(NotificationConsent.AGREED);
    }

    @Test
    @DisplayName("링크가 켜져 있으면 TUTORING409_6이고 토큰을 바꾸지 않는다")
    void 켜진_링크_다시_발급() {
        // given
        given(tutoringRepository.findById(TUTORING_ID)).willReturn(Optional.of(tutoring));
        given(participantRepository.findByIdForUpdate(41L)).willReturn(Optional.of(parent));

        // when & then
        assertErrorCode(() -> service.reissueLink(TEACHER_ID, TUTORING_ID, 41L), "TUTORING409_6");
        assertThat(parent.getLinkToken()).isEqualTo("parent-token");
        then(linkTokenGenerator).should(never()).generate();
    }

    @Test
    @DisplayName("다른 과외의 받는 사람이면 TUTORING404_4, 종료 과외면 TUTORING409_2이고 새 링크를 만들지 않는다")
    void 링크_다시_발급_불가() {
        // given
        parent.revokeLinkToken();
        given(tutoringRepository.findById(32L)).willReturn(Optional.of(tutoring));
        given(tutoringRepository.findById(TUTORING_ID)).willReturn(Optional.of(tutoring));
        given(participantRepository.findByIdForUpdate(41L)).willReturn(Optional.of(parent));

        // when & then
        assertErrorCode(() -> service.reissueLink(TEACHER_ID, 32L, 41L), "TUTORING404_4");
        tutoring.end(NOW);
        assertErrorCode(() -> service.reissueLink(TEACHER_ID, TUTORING_ID, 41L), "TUTORING409_2");
        assertThat(parent.getLinkToken()).isNull();
        then(linkTokenGenerator).should(never()).generate();
    }

    @Test
    @DisplayName("학생 받는 사람이 없으면 학생 행을 만들고 링크를 발급한다")
    void 학생_번호_추가() {
        // given
        given(tutoringRepository.findByIdForUpdate(TUTORING_ID)).willReturn(Optional.of(tutoring));
        given(participantRepository.findAllByTutoringIdAndRemovedAtIsNullOrderById(TUTORING_ID))
                .willReturn(List.of(parent));
        given(linkTokenGenerator.generate()).willReturn("student-token");
        given(participantRepository.save(any(Participant.class))).willAnswer(invocation -> {
            Participant saved = invocation.getArgument(0);
            ReflectionTestUtils.setField(saved, "id", 42L);
            return saved;
        });

        // when
        StudentPhoneResponse response = service.saveStudentPhone(TEACHER_ID, TUTORING_ID, "01000000003");

        // then
        ArgumentCaptor<Participant> saved = ArgumentCaptor.forClass(Participant.class);
        then(participantRepository).should().save(saved.capture());
        assertThat(saved.getValue().getPhone()).isEqualTo("01000000003");
        assertThat(saved.getValue().getLinkToken()).isEqualTo("student-token");
        assertThat(saved.getValue().getLinkIssuedAt()).isEqualTo(NOW);
        assertThat(response.participantId()).isEqualTo(42L);
    }

    @Test
    @DisplayName("학생 받는 사람이 있으면 번호만 바꾸고 링크는 그대로다")
    void 학생_번호_수정() {
        // given
        Participant student = Participant.createStudent(tutoring, "01000000003");
        student.issueLinkToken("student-token", NOW.minusDays(3));
        ReflectionTestUtils.setField(student, "id", 42L);
        given(tutoringRepository.findByIdForUpdate(TUTORING_ID)).willReturn(Optional.of(tutoring));
        given(participantRepository.findAllByTutoringIdAndRemovedAtIsNullOrderById(TUTORING_ID))
                .willReturn(List.of(parent, student));

        // when
        StudentPhoneResponse response = service.saveStudentPhone(TEACHER_ID, TUTORING_ID, "01000000004");

        // then
        assertThat(student.getPhone()).isEqualTo("01000000004");
        assertThat(student.getLinkToken()).isEqualTo("student-token");
        assertThat(response.participantId()).isEqualTo(42L);
        then(participantRepository).should(never()).save(any());
    }

    @Test
    @DisplayName("학부모 번호와 같으면 TUTORING400_3, 종료 과외는 TUTORING409_2이고 저장하지 않는다")
    void 학생_번호_저장_불가() {
        // given
        given(tutoringRepository.findByIdForUpdate(TUTORING_ID)).willReturn(Optional.of(tutoring));
        given(participantRepository.findAllByTutoringIdAndRemovedAtIsNullOrderById(TUTORING_ID))
                .willReturn(List.of(parent));

        // when & then
        assertErrorCode(() -> service.saveStudentPhone(TEACHER_ID, TUTORING_ID, PARENT_PHONE), "TUTORING400_3");
        tutoring.end(NOW);
        assertErrorCode(() -> service.saveStudentPhone(TEACHER_ID, TUTORING_ID, "01000000003"), "TUTORING409_2");
        then(participantRepository).should(never()).save(any());
    }

    @Test
    @DisplayName("학부모 번호를 바꾸면 번호만 바뀌고 링크는 그대로다")
    void 학부모_번호_수정() {
        // given
        given(tutoringRepository.findByIdForUpdate(TUTORING_ID)).willReturn(Optional.of(tutoring));
        given(participantRepository.findAllByTutoringIdAndRemovedAtIsNullOrderById(TUTORING_ID))
                .willReturn(List.of(parent));

        // when
        service.changeParentPhone(TEACHER_ID, TUTORING_ID, 41L, "01000000009");

        // then
        assertThat(parent.getPhone()).isEqualTo("01000000009");
        assertThat(parent.getLinkToken()).isEqualTo("parent-token");
    }

    @Test
    @DisplayName("학생 참여자 ID면 TUTORING404_4, 다른 받는 사람 번호와 같으면 TUTORING400_3, 종료 과외는 TUTORING409_2이고 번호는 그대로다")
    void 학부모_번호_수정_불가() {
        // given
        Participant student = Participant.createStudent(tutoring, "01000000003");
        ReflectionTestUtils.setField(student, "id", 42L);
        given(tutoringRepository.findByIdForUpdate(TUTORING_ID)).willReturn(Optional.of(tutoring));
        given(participantRepository.findAllByTutoringIdAndRemovedAtIsNullOrderById(TUTORING_ID))
                .willReturn(List.of(parent, student));

        // when & then
        assertErrorCode(() -> service.changeParentPhone(TEACHER_ID, TUTORING_ID, 42L, "01000000009"),
                "TUTORING404_4");
        assertErrorCode(() -> service.changeParentPhone(TEACHER_ID, TUTORING_ID, 41L, "01000000003"),
                "TUTORING400_3");
        tutoring.end(NOW);
        assertErrorCode(() -> service.changeParentPhone(TEACHER_ID, TUTORING_ID, 41L, "01000000009"),
                "TUTORING409_2");
        assertThat(parent.getPhone()).isEqualTo(PARENT_PHONE);
    }

    private static void assertErrorCode(ThrowingCallable call, String code) {
        assertThatThrownBy(call).isInstanceOf(ProjectException.class)
                .extracting(e -> ((ProjectException) e).getErrorCode().getCode()).isEqualTo(code);
    }
}
