package com.sudam.domain.record.service;

import com.sudam.domain.cycle.entity.Cycle;
import com.sudam.domain.participant.entity.Participant;
import com.sudam.domain.participant.enums.ParticipantLabel;
import com.sudam.domain.participant.service.ParticipantLinkService;
import com.sudam.domain.record.dto.response.ParentLessonUpdateResponse;
import com.sudam.domain.record.dto.response.SessionHomeworkResponse;
import com.sudam.domain.record.entity.SessionProgress;
import com.sudam.domain.record.entity.SessionRecord;
import com.sudam.domain.record.enums.HomeworkResult;
import com.sudam.domain.record.enums.Understanding;
import com.sudam.domain.record.repository.SessionProgressRepository;
import com.sudam.domain.record.repository.SessionRecordRepository;
import com.sudam.domain.session.entity.Session;
import com.sudam.domain.session.repository.SessionRepository;
import com.sudam.domain.share.enums.ShareKind;
import com.sudam.domain.share.service.LinkShareRecorder;
import com.sudam.domain.tutoring.entity.Textbook;
import com.sudam.domain.tutoring.entity.Tutoring;
import com.sudam.domain.tutoring.entity.TutoringPolicy;
import com.sudam.domain.tutoring.enums.PaymentTiming;
import com.sudam.domain.tutoring.enums.ProgressUnit;
import com.sudam.domain.tutoring.repository.TutoringPolicyRepository;
import com.sudam.domain.user.entity.TeacherProfile;
import com.sudam.domain.user.entity.User;
import com.sudam.domain.user.enums.Provider;
import com.sudam.domain.user.enums.Subject;
import com.sudam.global.exception.ProjectException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.inOrder;

@ExtendWith(MockitoExtension.class)
@DisplayName("SessionRecordLinkService 수업 근황 · 다음 숙제 링크")
class SessionRecordLinkServiceTest {

    private static final String PARENT_TOKEN = "mother-token";
    private static final String STUDENT_TOKEN = "student-token";
    private static final Long TUTORING_ID = 10L;
    private static final Long SESSION_ID = 301L;
    private static final LocalDate DATE = LocalDate.of(2026, 9, 30);
    private static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");
    private static final LocalDateTime NOW = LocalDateTime.of(2026, 9, 30, 21, 0);

    @Mock private ParticipantLinkService participantLinkService;
    @Mock private SessionRecordRepository sessionRecordRepository;
    @Mock private SessionProgressRepository sessionProgressRepository;
    @Mock private SessionRepository sessionRepository;
    @Mock private TutoringPolicyRepository tutoringPolicyRepository;
    @Mock private LinkShareRecorder linkShareRecorder;

    private SessionRecordLinkService service;
    private Tutoring tutoring;
    private Cycle cycle;
    private Textbook textbook;
    private Participant parent;

    @BeforeEach
    void setUp() {
        service = new SessionRecordLinkService(participantLinkService, sessionRecordRepository,
                sessionProgressRepository, sessionRepository, tutoringPolicyRepository, linkShareRecorder,
                Clock.fixed(NOW.atZone(SEOUL).toInstant(), SEOUL));
        TeacherProfile teacher = TeacherProfile.create(
                User.createTeacher(Provider.KAKAO, "kakao-1", "teacher@sudam.app"), "한서윤", List.of(Subject.ENGLISH), null);
        tutoring = withId(Tutoring.builder().teacher(teacher).subjects(List.of(Subject.ENGLISH))
                .studentName("윤서아").gradeLevel(9).gradeSchoolYear(2026).build(), TUTORING_ID);
        cycle = withId(Cycle.open(tutoring, 1, LocalDateTime.of(2026, 9, 1, 9, 0)), 88L);
        textbook = withId(Textbook.builder().tutoring(tutoring).name("수능특강").progressUnit(ProgressUnit.CUSTOM)
                .customUnitLabel("강").build(), 11L);
        parent = withId(Participant.createParent(tutoring, ParticipantLabel.MOTHER, "01000000002"), 31L);
    }

    @Test
    @DisplayName("수업 근황은 수업 현황 n/N · 이해도 · 지난 숙제 · 오늘 진도 · 다음 숙제와 지난 근황(날짜 · 진도)을 담고, 첫 입장 초대 수락과 근황 공유 열람을 처리한다. 비공개인 관찰 메모는 담지 않는다")
    void 수업_근황() {
        // given: 9/26 · 9/28에 기록하고 오늘(9/30) 7번째 인정 회차
        Session older = session(299L, DATE.minusDays(4));
        Session previous = session(300L, DATE.minusDays(2));
        Session today = session(SESSION_ID, DATE);
        given(participantLinkService.resolveParent(PARENT_TOKEN)).willReturn(parent);
        given(sessionRecordRepository.findWithTutoringBySessionId(SESSION_ID)).willReturn(Optional.of(
                SessionRecord.create(today, Understanding.HIGH, HomeworkResult.DONE, "7강 예습", "관계대명사 what을 구분해요.")));
        given(sessionRecordRepository.findRecentBefore(eq(TUTORING_ID), eq(DATE), any())).willReturn(List.of(
                SessionRecord.create(previous, Understanding.MEDIUM, null, null, null),
                SessionRecord.create(older, Understanding.MEDIUM, null, null, null)));
        given(sessionProgressRepository.findAllWithTextbookBySessionIdIn(List.of(SESSION_ID, 300L, 299L)))
                .willReturn(List.of(progress(today, 5), progress(previous, 4), progress(older, 3)));
        given(sessionRepository.findRecognizedInCycle(88L)).willReturn(List.of(
                session(1L, DATE.minusDays(20)), session(2L, DATE.minusDays(18)), session(3L, DATE.minusDays(16)),
                session(4L, DATE.minusDays(14)), older, previous, today));
        given(tutoringPolicyRepository.findAllByTutoringId(TUTORING_ID)).willReturn(List.of(policy(8)));

        // when
        ParentLessonUpdateResponse response = service.getLessonUpdate(PARENT_TOKEN, SESSION_ID);

        // then
        assertThat(response.studentName()).isEqualTo("윤서아");
        assertThat(response.teacherName()).isEqualTo("한서윤");
        assertThat(response.date()).isEqualTo(DATE);
        assertThat(response.cycle()).isEqualTo(new ParentLessonUpdateResponse.Cycle(7, 8));
        assertThat(response.understanding()).isEqualTo(Understanding.HIGH);
        assertThat(response.previousHomeworkResult()).isEqualTo(HomeworkResult.DONE);
        assertThat(response.progress()).containsExactly(
                new ParentLessonUpdateResponse.Progress("수능특강", ProgressUnit.CUSTOM, "강", 5));
        assertThat(response.nextHomework()).isEqualTo("7강 예습");
        assertThat(response.observationMemo()).isNull();
        assertThat(response.recentUpdates())
                .extracting(ParentLessonUpdateResponse.RecentUpdate::date,
                        update -> update.progress().getFirst().endPosition())
                .containsExactly(tuple(DATE.minusDays(2), 4), tuple(DATE.minusDays(4), 3));
        then(participantLinkService).should().acceptInvite(parent);
        then(linkShareRecorder).should().markSessionViewed(ShareKind.LESSON_UPDATE, SESSION_ID, 31L, NOW);
    }

    @Test
    @DisplayName("다른 과외의 회차거나 기록 전 회차면 RECORD404_5")
    void 다른_과외_회차() {
        // given
        Tutoring other = withId(Tutoring.builder().teacher(tutoring.getTeacher()).subjects(List.of(Subject.MATH))
                .studentName("이도윤").gradeLevel(8).gradeSchoolYear(2026).build(), 99L);
        Session otherSession = withId(Session.completeExtra(other, cycle, DATE), SESSION_ID);
        given(participantLinkService.resolveParent(PARENT_TOKEN)).willReturn(parent);
        given(sessionRecordRepository.findWithTutoringBySessionId(SESSION_ID)).willReturn(Optional.of(
                SessionRecord.create(otherSession, Understanding.HIGH, null, "7강 예습", null)));
        given(sessionRecordRepository.findWithTutoringBySessionId(400L)).willReturn(Optional.empty());

        // when & then
        assertRecordNotFound(() -> service.getLessonUpdate(PARENT_TOKEN, SESSION_ID));
        assertRecordNotFound(() -> service.getHomework(PARENT_TOKEN, 400L));
        then(linkShareRecorder).shouldHaveNoInteractions();
    }

    @Test
    @DisplayName("학부모 다음 숙제는 선생님 이름 · 수업 날짜 · 그 회차 교재 · 다음 숙제를 담는다")
    void 학부모_다음_숙제() {
        // given
        Session today = session(SESSION_ID, DATE);
        givenRecord(today, "7강 예습");

        // when
        SessionHomeworkResponse response = service.getHomework(PARENT_TOKEN, SESSION_ID);

        // then
        assertThat(response).isEqualTo(new SessionHomeworkResponse("한서윤", DATE, List.of("수능특강"), "7강 예습"));
        then(participantLinkService).should().acceptInvite(parent);
        then(linkShareRecorder).should().markSessionViewed(ShareKind.HOMEWORK, SESSION_ID, 31L, NOW);
    }

    @Test
    @DisplayName("카톡을 보낸 뒤 기록에서 숙제를 지웠으면 404가 아니라 nextHomework가 null이다")
    void 숙제가_비면_null() {
        // given
        givenRecord(session(SESSION_ID, DATE), null);

        // when
        SessionHomeworkResponse response = service.getHomework(PARENT_TOKEN, SESSION_ID);

        // then
        assertThat(response.nextHomework()).isNull();
        assertThat(response.textbooks()).containsExactly("수능특강");
    }

    @Test
    @DisplayName("학생 링크로도 같은 다음 숙제를 열고, 학생 첫 입장 초대 수락을 처리한다")
    void 학생_다음_숙제() {
        // given
        Participant student = withId(Participant.createStudent(tutoring, "01000000003"), 32L);
        Session today = session(SESSION_ID, DATE);
        given(participantLinkService.resolveStudent(STUDENT_TOKEN)).willReturn(student);
        given(sessionRecordRepository.findWithTutoringBySessionId(SESSION_ID)).willReturn(Optional.of(
                SessionRecord.create(today, Understanding.HIGH, null, "7강 예습", null)));
        given(sessionProgressRepository.findAllWithTextbookBySessionIdIn(anyCollection()))
                .willReturn(List.of(progress(today, 5)));

        // when
        SessionHomeworkResponse response = service.getHomeworkForStudent(STUDENT_TOKEN, SESSION_ID);

        // then
        assertThat(response.nextHomework()).isEqualTo("7강 예습");
        then(participantLinkService).should().acceptInvite(student);
        then(linkShareRecorder).should().markSessionViewed(ShareKind.HOMEWORK, SESSION_ID, 32L, NOW);
    }

    @Test
    @DisplayName("열람 기록(link_shares)을 초대 수락(participants)보다 먼저 저장한다 (공유 만들기와 잠금 순서가 반대면 교착이 난다)")
    void 잠금_순서() {
        // given
        Participant student = withId(Participant.createStudent(tutoring, "01000000003"), 32L);
        given(participantLinkService.resolveStudent(STUDENT_TOKEN)).willReturn(student);
        givenRecord(session(SESSION_ID, DATE), "7강 예습");
        given(tutoringPolicyRepository.findAllByTutoringId(TUTORING_ID)).willReturn(List.of(policy(8)));

        // when
        service.getLessonUpdate(PARENT_TOKEN, SESSION_ID);
        service.getHomework(PARENT_TOKEN, SESSION_ID);
        service.getHomeworkForStudent(STUDENT_TOKEN, SESSION_ID);

        // then
        InOrder order = inOrder(linkShareRecorder, participantLinkService);
        then(linkShareRecorder).should(order).markSessionViewed(ShareKind.LESSON_UPDATE, SESSION_ID, 31L, NOW);
        then(participantLinkService).should(order).acceptInvite(parent);
        then(linkShareRecorder).should(order).markSessionViewed(ShareKind.HOMEWORK, SESSION_ID, 31L, NOW);
        then(participantLinkService).should(order).acceptInvite(parent);
        then(linkShareRecorder).should(order).markSessionViewed(ShareKind.HOMEWORK, SESSION_ID, 32L, NOW);
        then(participantLinkService).should(order).acceptInvite(student);
    }

    private void givenRecord(Session session, String nextHomework) {
        given(participantLinkService.resolveParent(PARENT_TOKEN)).willReturn(parent);
        given(sessionRecordRepository.findWithTutoringBySessionId(session.getId())).willReturn(Optional.of(
                SessionRecord.create(session, Understanding.HIGH, null, nextHomework, null)));
        given(sessionProgressRepository.findAllWithTextbookBySessionIdIn(List.of(session.getId())))
                .willReturn(List.of(progress(session, 5)));
    }

    private void assertRecordNotFound(org.assertj.core.api.ThrowableAssert.ThrowingCallable call) {
        assertThatThrownBy(call)
                .isInstanceOf(ProjectException.class)
                .extracting(e -> ((ProjectException) e).getErrorCode().getCode())
                .isEqualTo("RECORD404_5");
    }

    private Session session(Long id, LocalDate date) {
        return withId(Session.completeExtra(tutoring, cycle, date), id);
    }

    private SessionProgress progress(Session session, int endPosition) {
        return SessionProgress.create(session, textbook, endPosition, endPosition);
    }

    private TutoringPolicy policy(int settlementCount) {
        return TutoringPolicy.builder().tutoring(tutoring).effectiveCycleNo(1).settlementSessionCnt(settlementCount)
                .paymentTiming(PaymentTiming.PREPAID).tuitionFee(360_000)
                .bankName("국민").accountNumber("123-456-789012").accountHolder("한서윤").build();
    }

    private static <T> T withId(T entity, Long id) {
        ReflectionTestUtils.setField(entity, "id", id);
        return entity;
    }
}
