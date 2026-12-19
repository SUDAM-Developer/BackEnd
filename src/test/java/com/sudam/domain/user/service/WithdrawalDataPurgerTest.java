package com.sudam.domain.user.service;

import com.sudam.domain.participant.entity.Participant;
import com.sudam.domain.participant.enums.ParticipantLabel;
import com.sudam.domain.participant.repository.ParticipantRepository;
import com.sudam.domain.payment.PaymentFixtures;
import com.sudam.domain.record.repository.SessionProgressRepository;
import com.sudam.domain.record.repository.SessionRecordRepository;
import com.sudam.domain.report.repository.SettlementReportRepository;
import com.sudam.domain.schedule.repository.TeacherEventRepository;
import com.sudam.domain.schedule.service.CalendarSubscriptionService;
import com.sudam.domain.tutoring.entity.Tutoring;
import com.sudam.domain.tutoring.repository.TutoringRepository;
import com.sudam.domain.user.entity.TeacherProfile;
import com.sudam.domain.user.enums.Subject;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
@DisplayName("WithdrawalDataPurger 탈퇴 시 과외 · 수업 기록 · 연락처 파기")
class WithdrawalDataPurgerTest {

    private static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");
    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 18, 21, 0);
    private static final Long TEACHER_ID = 7L;

    @Mock private TutoringRepository tutoringRepository;
    @Mock private ParticipantRepository participantRepository;
    @Mock private CalendarSubscriptionService calendarSubscriptionService;
    @Mock private SessionRecordRepository sessionRecordRepository;
    @Mock private SessionProgressRepository sessionProgressRepository;
    @Mock private SettlementReportRepository settlementReportRepository;
    @Mock private TeacherEventRepository teacherEventRepository;

    private WithdrawalDataPurger purger;
    private Tutoring tutoring;

    @BeforeEach
    void setUp() {
        purger = new WithdrawalDataPurger(tutoringRepository, participantRepository, calendarSubscriptionService,
                sessionRecordRepository, sessionProgressRepository, settlementReportRepository, teacherEventRepository,
                Clock.fixed(NOW.atZone(SEOUL).toInstant(), SEOUL));
        TeacherProfile teacher = PaymentFixtures.teacher(TEACHER_ID, "한서윤");
        tutoring = Tutoring.builder().teacher(teacher).subjects(List.of(Subject.ENGLISH)).studentName("윤서아")
                .gradeLevel(9).gradeSchoolYear(2026).build();
    }

    @Test
    @DisplayName("학부모 · 학생은 구독 주소를 폐기한 뒤 링크 토큰 폐기 · 연락처 파기로 삭제하고, 과외는 학생 이름을 지워 논리 삭제한다")
    void 참여자_과외_파기() {
        // given
        Participant parent = Participant.createParent(tutoring, ParticipantLabel.MOTHER, "01012345678");
        parent.issueLinkToken("parent-token", NOW.minusDays(10));
        Participant student = Participant.createStudent(tutoring, "01087654321");
        student.issueLinkToken("student-token", NOW.minusDays(10));
        given(participantRepository.findActiveIdsByTeacherId(TEACHER_ID)).willReturn(List.of(31L, 32L));
        given(participantRepository.findAllById(List.of(31L, 32L))).willReturn(List.of(parent, student));
        given(tutoringRepository.findAllByTeacherIdAndDeletedAtIsNull(TEACHER_ID)).willReturn(List.of(tutoring));

        // when
        purger.purge(TEACHER_ID);

        // then
        verify(calendarSubscriptionService).revokeForParticipant(31L);
        verify(calendarSubscriptionService).revokeForParticipant(32L);
        for (Participant participant : List.of(parent, student)) {
            assertThat(participant.getRemovedAt()).isEqualTo(NOW);
            assertThat(participant.getLinkToken()).isNull();
            assertThat(participant.getPhone()).isNull();
        }
        assertThat(tutoring.isDeleted()).isTrue();
        assertThat(tutoring.getStudentName()).isNull();
    }

    @Test
    @DisplayName("벌크 쿼리(구독 폐기 · 기록 삭제 · 코멘트 · 일정 메모)를 엔티티를 다시 읽기 전에 모두 끝낸다")
    void 벌크_먼저_엔티티_나중() {
        // given
        given(participantRepository.findActiveIdsByTeacherId(TEACHER_ID)).willReturn(List.of(31L));

        // when
        purger.purge(TEACHER_ID);

        // then
        InOrder inOrder = inOrder(calendarSubscriptionService, sessionProgressRepository, sessionRecordRepository,
                settlementReportRepository, teacherEventRepository, participantRepository, tutoringRepository);
        inOrder.verify(calendarSubscriptionService).revokeForParticipant(31L);
        inOrder.verify(sessionProgressRepository).deleteAllByTeacherId(TEACHER_ID);
        inOrder.verify(sessionRecordRepository).deleteAllByTeacherId(TEACHER_ID);
        inOrder.verify(settlementReportRepository).clearCommentsByTeacherId(TEACHER_ID);
        inOrder.verify(teacherEventRepository).deleteAllByTeacherId(TEACHER_ID, NOW);
        inOrder.verify(participantRepository).findAllById(List.of(31L));
        inOrder.verify(tutoringRepository).findAllByTeacherIdAndDeletedAtIsNull(TEACHER_ID);
    }

    @Test
    @DisplayName("참여자가 없으면 구독 폐기를 부르지 않고 기록 · 과외 파기만 한다")
    void 참여자_없음() {
        // given
        given(participantRepository.findActiveIdsByTeacherId(TEACHER_ID)).willReturn(List.of());

        // when
        purger.purge(TEACHER_ID);

        // then
        verify(calendarSubscriptionService, never()).revokeForParticipant(anyLong());
        verify(sessionRecordRepository).deleteAllByTeacherId(TEACHER_ID);
        verify(tutoringRepository).findAllByTeacherIdAndDeletedAtIsNull(TEACHER_ID);
    }
}
