package com.sudam.domain.tutoring.service;

import com.sudam.domain.consult.repository.ConsultStudentRepository;
import com.sudam.domain.invoice.repository.InvoiceRepository;
import com.sudam.domain.consult.entity.ConsultStudent;
import com.sudam.domain.curriculum.CurriculumFixtures;
import com.sudam.domain.payment.PaymentFixtures;
import com.sudam.domain.curriculum.entity.Curriculum;
import com.sudam.domain.curriculum.repository.CurriculumRepository;
import com.sudam.domain.cycle.repository.CycleRepository;
import com.sudam.domain.cycle.entity.Cycle;
import com.sudam.domain.makeup.entity.MakeupCandidate;
import com.sudam.domain.makeup.entity.MakeupRequest;
import com.sudam.domain.makeup.enums.MakeupRequestStatus;
import com.sudam.domain.makeup.repository.MakeupRequestRepository;
import com.sudam.domain.participant.entity.Participant;
import com.sudam.domain.participant.enums.NotificationConsent;
import com.sudam.domain.participant.enums.ParticipantLabel;
import com.sudam.domain.participant.enums.ParticipantRole;
import com.sudam.domain.participant.enums.ReceiveMethod;
import com.sudam.domain.participant.repository.ParticipantRepository;
import com.sudam.domain.record.repository.SessionProgressRepository;
import com.sudam.domain.record.repository.TextbookLastPosition;
import com.sudam.domain.session.entity.Session;
import com.sudam.domain.session.enums.CancelReason;
import com.sudam.domain.session.enums.SessionStatus;
import com.sudam.domain.session.enums.SessionType;
import com.sudam.domain.session.service.CycleTimeline;
import com.sudam.domain.session.service.LessonCalendar;
import com.sudam.domain.session.service.LessonSlot;
import com.sudam.domain.share.repository.LinkShareRepository;
import com.sudam.domain.share.repository.MakeupShareSentAt;
import com.sudam.domain.tutoring.dto.response.TutoringDetailResponse;
import com.sudam.domain.tutoring.entity.Textbook;
import com.sudam.domain.tutoring.entity.Tutoring;
import com.sudam.domain.tutoring.entity.TutoringPolicy;
import com.sudam.domain.tutoring.entity.TutoringSchedule;
import com.sudam.domain.tutoring.entity.TutoringSetting;
import com.sudam.domain.tutoring.enums.ParentUpdateFrequency;
import com.sudam.domain.tutoring.enums.PaymentTiming;
import com.sudam.domain.tutoring.enums.PresetType;
import com.sudam.domain.tutoring.enums.ProgressUnit;
import com.sudam.domain.tutoring.enums.ReceiveStatus;
import com.sudam.domain.tutoring.enums.TutoringStatus;
import com.sudam.domain.tutoring.repository.TextbookRepository;
import com.sudam.domain.tutoring.repository.TutoringPolicyRepository;
import com.sudam.domain.tutoring.repository.TutoringRepository;
import com.sudam.domain.tutoring.repository.TutoringScheduleRepository;
import com.sudam.domain.tutoring.repository.TutoringSettingRepository;
import com.sudam.domain.user.entity.TeacherProfile;
import com.sudam.domain.user.entity.User;
import com.sudam.domain.user.enums.Provider;
import com.sudam.domain.user.enums.Subject;
import com.sudam.global.exception.ProjectException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.mock;

@ExtendWith(MockitoExtension.class)
// 상세는 카드마다 다른 조회를 쓰므로 공통 스텁을 한곳에 두고, 테스트마다 쓰지 않는 스텁은 허용한다.
@MockitoSettings(strictness = Strictness.LENIENT)
@DisplayName("TutoringDetailService 학생 상세")
class TutoringDetailServiceTest {

    private static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");
    // 2026-12-14(월) 15:00
    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 14, 15, 0);
    private static final LocalDate TODAY = NOW.toLocalDate();
    private static final Long TEACHER_ID = 1L;
    private static final Long TUTORING_ID = 10L;

    @Mock private TutoringRepository tutoringRepository;
    @Mock private TutoringPolicyRepository tutoringPolicyRepository;
    @Mock private TutoringScheduleRepository tutoringScheduleRepository;
    @Mock private TutoringSettingRepository tutoringSettingRepository;
    @Mock private TextbookRepository textbookRepository;
    @Mock private SessionProgressRepository sessionProgressRepository;
    @Mock private ParticipantRepository participantRepository;
    @Mock private MakeupRequestRepository makeupRequestRepository;
    @Mock private LinkShareRepository linkShareRepository;
    @Mock private LessonCalendar lessonCalendar;
    @Mock private CycleRepository cycleRepository;
    @Mock private NextCycleStartFinder nextCycleStartFinder;
    @Mock private InvoiceRepository invoiceRepository;
    @Mock private CurriculumRepository curriculumRepository;
    @Mock private ConsultStudentRepository consultStudentRepository;

    private TutoringDetailService tutoringDetailService;
    private Tutoring tutoring;
    private List<Participant> participants;

    @BeforeEach
    void setUp() {
        tutoringDetailService = new TutoringDetailService(tutoringRepository, tutoringPolicyRepository,
                tutoringScheduleRepository, tutoringSettingRepository, textbookRepository, sessionProgressRepository,
                participantRepository, makeupRequestRepository, linkShareRepository, lessonCalendar, cycleRepository, nextCycleStartFinder,
                invoiceRepository,
                Clock.fixed(NOW.atZone(SEOUL).toInstant(), SEOUL), curriculumRepository, consultStudentRepository);
        tutoring = tutoring(TEACHER_ID, 10);
        participants = new ArrayList<>(List.of(parent(31L, ParticipantLabel.MOTHER, NotificationConsent.AGREED)));
        givenTutoringData();
    }

    @Test
    @DisplayName("학생 · 사이클 · 정산 조건(회당 단가 · 은행 표시 이름 · 전체 계좌) · 설정 · 일정을 한 번에 돌려준다")
    void 기본_조립() {
        // when
        TutoringDetailResponse response = tutoringDetailService.get(TEACHER_ID, TUTORING_ID);

        // then
        assertThat(response.tutoringId()).isEqualTo(TUTORING_ID);
        assertThat(response.status()).isEqualTo(TutoringStatus.ACTIVE);
        assertThat(response.endedAt()).isNull();
        assertThat(response.student()).isEqualTo(
                new TutoringDetailResponse.Student("윤서아", 10, "고1", null, "영어", false));
        assertThat(response.cycle()).isEqualTo(new TutoringDetailResponse.CycleItem(2, 5, 8));
        assertThat(response.currentPolicy()).isEqualTo(new TutoringDetailResponse.Policy(77L, 8,
                PaymentTiming.PREPAID, 360_000, 45_000, false,
                new TutoringDetailResponse.Account("004", "국민", "12345678901492", "한서윤")));
        assertThat(response.curriculum()).isNull();
        assertThat(response.settings()).isEqualTo(new TutoringDetailResponse.Settings(
                ParentUpdateFrequency.EVERY_SESSION, true, false, PresetType.THOROUGH));
        assertThat(response.schedules()).containsExactly(
                new TutoringDetailResponse.Schedule(7L, 1, LocalTime.of(18, 0), LocalTime.of(19, 30)),
                new TutoringDetailResponse.Schedule(8L, 3, LocalTime.of(18, 0), LocalTime.of(19, 30)));
    }

    @Test
    @DisplayName("커리큘럼으로 만든 과외면 커리큘럼 카드(목표 · 기간 · 커리큘럼 ID)를 준다")
    void 커리큘럼_카드() {
        // given
        TeacherProfile owner = PaymentFixtures.teacher(TEACHER_ID, "한서윤");
        ConsultStudent student = CurriculumFixtures.consultStudent(12L, owner, null);
        Curriculum curriculum = CurriculumFixtures.generated(30L, owner, student,
                NOW.minusDays(3));
        given(curriculumRepository.findByTutoringId(TUTORING_ID)).willReturn(Optional.of(curriculum));

        // when
        TutoringDetailResponse response = tutoringDetailService.get(TEACHER_ID, TUTORING_ID);

        // then
        assertThat(response.curriculum()).isEqualTo(new TutoringDetailResponse.CurriculumCard(30L,
                "중위권 → 12월 기말고사 내신 대비", "3개월", "주 2회", true));
        assertThat(response.curriculumDraft()).isNull();
    }

    @Test
    @DisplayName("이 과외용으로 받은 커리큘럼은 확정 전에도 linked=false로 보여 주고, 끝난 과외면 보여 주지 않는다")
    void 확정_전_커리큘럼_카드() {
        // given
        TeacherProfile owner = PaymentFixtures.teacher(TEACHER_ID, "한서윤");
        Curriculum curriculum = CurriculumFixtures.generated(30L, owner,
                CurriculumFixtures.consultStudentFor(12L, owner, tutoring), NOW.minusDays(1));
        given(curriculumRepository
                .findTopByConsultStudentTargetTutoringIdAndTutoringIsNullAndGeneratedAtIsNotNullAndDeletedAtIsNullOrderByIdDesc(
                        TUTORING_ID)).willReturn(Optional.of(curriculum));

        // when
        TutoringDetailResponse response = tutoringDetailService.get(TEACHER_ID, TUTORING_ID);

        // then
        assertThat(response.curriculum()).isEqualTo(new TutoringDetailResponse.CurriculumCard(30L,
                "중위권 → 12월 기말고사 내신 대비", "3개월", "주 2회", false));
        assertThat(response.curriculumDraft()).isNull();
        tutoring.end(NOW);
        assertThat(tutoringDetailService.get(TEACHER_ID, TUTORING_ID).curriculum()).isNull();
    }

    @Test
    @DisplayName("학생 정보만 저장하고 커리큘럼은 아직 없으면(입금 확인 중) curriculumDraft로 이어갈 상담 학생을 준다")
    void 입금_확인_중_이어가기() {
        // given
        TeacherProfile owner = PaymentFixtures.teacher(TEACHER_ID, "한서윤");
        given(consultStudentRepository.findTopByTargetTutoringIdAndTutoringIsNullAndDeletedAtIsNullOrderByIdDesc(
                TUTORING_ID)).willReturn(Optional.of(CurriculumFixtures.consultStudentFor(12L, owner, tutoring)));

        // when
        TutoringDetailResponse response = tutoringDetailService.get(TEACHER_ID, TUTORING_ID);

        // then
        assertThat(response.curriculum()).isNull();
        assertThat(response.curriculumDraft()).isEqualTo(new TutoringDetailResponse.CurriculumDraft(12L));
    }

    @Test
    @DisplayName("진행 중 사이클에 적용되는 정책을 쓴다 (다음 사이클 예정 정책은 쓰지 않는다)")
    void 진행_중_사이클_정책() {
        // given — 3사이클부터 380,000원 예정
        TutoringPolicy scheduled = withId(policy(3, 380_000), 90L);
        given(tutoringPolicyRepository.findAllByTutoringId(TUTORING_ID))
                .willReturn(List.of(withId(policy(1, 360_000), 77L), scheduled));

        // when
        TutoringDetailResponse response = tutoringDetailService.get(TEACHER_ID, TUTORING_ID);

        // then
        assertThat(response.currentPolicy().policyId()).isEqualTo(77L);
        assertThat(response.currentPolicy().tuitionFee()).isEqualTo(360_000);
    }

    @Test
    @DisplayName("예정 수업료가 있으면 scheduledPolicy와 변경 이력(최신순, 예정 줄 포함)을 담는다")
    void 예정_수업료와_변경_이력() {
        // given — 진행 중 2사이클, 1사이클부터 360,000원, 3사이클부터 380,000원 예정
        LocalDate nextStart = LocalDate.of(2026, 12, 21);
        given(tutoringPolicyRepository.findAllByTutoringId(TUTORING_ID))
                .willReturn(List.of(withId(policy(1, 360_000), 77L), withId(policy(3, 380_000), 90L)));
        given(nextCycleStartFinder.find(tutoring)).willReturn(Optional.of(nextStart));
        Cycle first = Cycle.open(tutoring, 1, LocalDateTime.of(2026, 9, 1, 10, 0));
        Cycle second = Cycle.open(tutoring, 2, LocalDateTime.of(2026, 10, 27, 20, 0));
        given(cycleRepository.findAllByTutoringIdOrderByCycleNo(TUTORING_ID)).willReturn(List.of(first, second));

        // when
        TutoringDetailResponse response = tutoringDetailService.get(TEACHER_ID, TUTORING_ID);

        // then
        assertThat(response.scheduledPolicy()).isEqualTo(
                new TutoringDetailResponse.ScheduledPolicy(90L, 3, nextStart, 380_000, 47_500));
        assertThat(response.policyHistory()).extracting(TutoringDetailResponse.PolicyHistoryItem::policyId,
                        TutoringDetailResponse.PolicyHistoryItem::effectiveFromDate,
                        TutoringDetailResponse.PolicyHistoryItem::scheduled)
                .containsExactly(tuple(90L, nextStart, true), tuple(77L, LocalDate.of(2026, 9, 1), false));
    }

    @Test
    @DisplayName("예정 수업료가 없으면 scheduledPolicy는 null이고 다음 사이클 시작일은 계산하지 않는다")
    void 예정_수업료_없음() {
        // when
        TutoringDetailResponse response = tutoringDetailService.get(TEACHER_ID, TUTORING_ID);

        // then
        assertThat(response.scheduledPolicy()).isNull();
        assertThat(response.policyHistory()).singleElement()
                .satisfies(item -> assertThat(item.scheduled()).isFalse());
        then(nextCycleStartFinder).shouldHaveNoInteractions();
    }

    @Test
    @DisplayName("다른 선생님의 과외면 TUTORING404_2다")
    void 남의_과외() {
        // given
        given(tutoringRepository.findById(TUTORING_ID)).willReturn(Optional.of(tutoring(2L, 10)));

        // when & then
        assertErrorCode(() -> tutoringDetailService.get(TEACHER_ID, TUTORING_ID), "TUTORING404_2");
    }

    @Test
    @DisplayName("삭제된 과외 · 없는 과외면 TUTORING404_2다")
    void 삭제된_과외() {
        // given
        tutoring.delete(NOW.minusDays(1));

        // when & then
        assertErrorCode(() -> tutoringDetailService.get(TEACHER_ID, TUTORING_ID), "TUTORING404_2");
        given(tutoringRepository.findById(TUTORING_ID)).willReturn(Optional.empty());
        assertErrorCode(() -> tutoringDetailService.get(TEACHER_ID, TUTORING_ID), "TUTORING404_2");
    }

    @Test
    @DisplayName("교재는 오늘까지 기록한 마지막 진도를, 기록이 없으면 시작 진도를 쓰고 사용 종료 여부를 함께 준다")
    void 교재_마지막_진도() {
        // given
        Textbook recorded = withId(textbook("수능특강 영어", 2), 210L);
        Textbook fresh = withId(textbook("Grammar Zone", 3), 211L);
        ReflectionTestUtils.setField(fresh, "endedAt", NOW.minusDays(2));
        given(textbookRepository.findAllByTutoringIdOrderById(TUTORING_ID)).willReturn(List.of(recorded, fresh));
        // 최신 회차부터 — 같은 교재의 첫 행이 마지막 진도다
        given(sessionProgressRepository.findPositionsBefore(TUTORING_ID, TODAY.plusDays(1))).willReturn(List.of(
                new TextbookLastPosition(210L, 6), new TextbookLastPosition(210L, 4)));

        // when
        TutoringDetailResponse response = tutoringDetailService.get(TEACHER_ID, TUTORING_ID);

        // then
        assertThat(response.textbooks()).containsExactly(
                new TutoringDetailResponse.TextbookItem(210L, "수능특강 영어", ProgressUnit.UNIT, null, 6, false),
                new TutoringDetailResponse.TextbookItem(211L, "Grammar Zone", ProgressUnit.UNIT, null, 3, true));
    }

    @ParameterizedTest(name = "{0} · 수신 {1} · 동의 {2} · 번호 {3} · 학년 {4} · 보호자 동의 {5} → {6}")
    @CsvSource(nullValues = "null", value = {
            "PARENT, NONE, AGREED, 01000000002, 10, false, NOT_RECEIVING",
            "PARENT, APP, AGREED, 01000000002, 10, false, APP",
            "PARENT, LINK, REJECTED, 01000000002, 10, false, CONSENT_REJECTED",
            "PARENT, LINK, PENDING, 01000000002, 10, false, INVITE_PENDING",
            "PARENT, LINK, AGREED, 01000000002, 10, false, LINK",
            "STUDENT, LINK, PENDING, 01000000003, 7, false, GUARDIAN_CONSENT_PENDING",
            "STUDENT, LINK, PENDING, 01000000003, 7, true, INVITE_PENDING",
            "STUDENT, LINK, AGREED, 01000000003, 10, false, LINK",
    })
    @DisplayName("받는 사람 상태는 링크 끔 → 수신 방법 → 보호자 동의 → 수신 동의 순으로 정한다")
    void 받는_사람_상태(ParticipantRole role, ReceiveMethod method, NotificationConsent consent, String phone,
                     int gradeLevel, boolean guardianConsented, ReceiveStatus expected) {
        // given
        tutoring = tutoring(TEACHER_ID, gradeLevel);
        given(tutoringRepository.findById(TUTORING_ID)).willReturn(Optional.of(tutoring));
        Participant participant = role == ParticipantRole.PARENT
                ? Participant.createParent(tutoring, ParticipantLabel.MOTHER, phone)
                : Participant.createStudent(tutoring, phone);
        withId(participant, 40L);
        participant.issueLinkToken("token-40", NOW);
        ReflectionTestUtils.setField(participant, "receiveMethod", method);
        ReflectionTestUtils.setField(participant, "notificationConsent", consent);
        if (guardianConsented) {
            ReflectionTestUtils.setField(participant, "guardianConsentAt", NOW.minusDays(1));
        }
        participants.clear();
        participants.add(participant);

        // when
        TutoringDetailResponse response = tutoringDetailService.get(TEACHER_ID, TUTORING_ID);

        // then
        assertThat(response.receivers()).extracting(TutoringDetailResponse.Receiver::receiveStatus)
                .containsExactly(expected);
    }

    @Test
    @DisplayName("선생님이 링크를 끈 받는 사람은 다른 상태보다 먼저 LINK_REVOKED다")
    void 링크_끈_받는_사람() {
        // given
        Participant revoked = parent(31L, ParticipantLabel.MOTHER, NotificationConsent.AGREED);
        revoked.revokeLinkToken();
        participants.clear();
        participants.add(revoked);

        // when
        TutoringDetailResponse response = tutoringDetailService.get(TEACHER_ID, TUTORING_ID);

        // then
        assertThat(response.receivers()).extracting(TutoringDetailResponse.Receiver::receiveStatus)
                .containsExactly(ReceiveStatus.LINK_REVOKED);
    }

    @Test
    @DisplayName("받는 사람은 학부모 먼저, 같은 역할은 등록 순이다")
    void 받는_사람_정렬() {
        // given
        participants.clear();
        Participant student = withId(Participant.createStudent(tutoring, "01000000003"), 30L);
        student.issueLinkToken("token-30", NOW);
        participants.add(student);
        participants.add(parent(31L, ParticipantLabel.MOTHER, NotificationConsent.AGREED));
        participants.add(parent(32L, ParticipantLabel.FATHER, NotificationConsent.PENDING));

        // when
        TutoringDetailResponse response = tutoringDetailService.get(TEACHER_ID, TUTORING_ID);

        // then
        assertThat(response.receivers()).containsExactly(
                new TutoringDetailResponse.Receiver(31L, ParticipantRole.PARENT, ParticipantLabel.MOTHER,
                        ReceiveStatus.LINK),
                new TutoringDetailResponse.Receiver(32L, ParticipantRole.PARENT, ParticipantLabel.FATHER,
                        ReceiveStatus.INVITE_PENDING),
                new TutoringDetailResponse.Receiver(30L, ParticipantRole.STUDENT, null,
                        ReceiveStatus.INVITE_PENDING));
    }

    @Test
    @DisplayName("다음 수업은 휴강과 오늘 이미 시작한 수업을 건너뛴 첫 회차다")
    void 다음_수업() {
        // given
        given(lessonCalendar.lessonsOf(List.of(tutoring), TODAY, TODAY.plusWeeks(8))).willReturn(List.of(
                slot(TODAY, 14, SessionStatus.SCHEDULED, SessionType.REGULAR),
                slot(TODAY.plusDays(2), 18, SessionStatus.CANCELED, SessionType.REGULAR),
                slot(TODAY.plusDays(3), 17, SessionStatus.SCHEDULED, SessionType.MAKEUP)));

        // when
        TutoringDetailResponse response = tutoringDetailService.get(TEACHER_ID, TUTORING_ID);

        // then
        assertThat(response.upcoming().nextLesson()).isEqualTo(new TutoringDetailResponse.NextLesson(
                TODAY.plusDays(3), LocalTime.of(17, 0), LocalTime.of(18, 30), SessionType.MAKEUP, false));
        assertThat(response.upcoming().makeup()).isNull();
    }

    @Test
    @DisplayName("동의한 학부모가 없으면 일정 카드(upcoming)는 null이다")
    void 동의한_학부모가_없으면_일정_없음() {
        // given
        participants.clear();
        participants.add(parent(31L, ParticipantLabel.MOTHER, NotificationConsent.PENDING));

        // when
        TutoringDetailResponse response = tutoringDetailService.get(TEACHER_ID, TUTORING_ID);

        // then
        assertThat(response.upcoming()).isNull();
    }

    @Test
    @DisplayName("종료한 과외는 일정 카드(upcoming)가 null이고 종료 시각을 준다")
    void 종료_과외() {
        // given
        tutoring.end(NOW.minusDays(3));

        // when
        TutoringDetailResponse response = tutoringDetailService.get(TEACHER_ID, TUTORING_ID);

        // then
        assertThat(response.status()).isEqualTo(TutoringStatus.ENDED);
        assertThat(response.endedAt()).isEqualTo(NOW.minusDays(3));
        assertThat(response.upcoming()).isNull();
    }

    @Test
    @DisplayName("후보 날짜가 모두 지난 선택 대기 보강은 학부모가 더 고를 수 없어 진행 중으로 보지 않는다")
    void 후보가_모두_만료된_보강() {
        // given — 후보 어제 20:00 하나뿐
        Session canceled = Session.cancelRegular(tutoring, null, null, TODAY.minusDays(5), CancelReason.TEACHER,
                false, NOW.minusDays(6));
        MakeupRequest expired = withId(MakeupRequest.send(canceled, List.of(
                new MakeupCandidate(TODAY.minusDays(1), LocalTime.of(20, 0), LocalTime.of(21, 30))),
                NOW.minusDays(5)), 503L);
        given(makeupRequestRepository.findOpenByTutoringId(any(), anyCollection())).willReturn(List.of(expired));

        // when
        TutoringDetailResponse response = tutoringDetailService.get(TEACHER_ID, TUTORING_ID);

        // then
        assertThat(response.upcoming().makeup()).isNull();
    }

    @Test
    @DisplayName("학부모 선택 대기 보강 요청이 있으면 날짜 없이 상태와 카톡 발송 여부를 준다")
    void 보강_선택_대기() {
        // given
        MakeupRequest sent = withId(makeupRequest(), 501L);
        given(makeupRequestRepository.findOpenByTutoringId(any(), anyCollection())).willReturn(List.of(sent));
        // 후보를 저장한 뒤 보강 카톡을 보냈다.
        given(linkShareRepository.findLastMakeupSentAt(List.of(501L)))
                .willReturn(List.of(new MakeupShareSentAt(501L, sent.getCandidatesSentAt().plusMinutes(1))));

        // when
        TutoringDetailResponse response = tutoringDetailService.get(TEACHER_ID, TUTORING_ID);

        // then
        assertThat(response.upcoming().makeup()).isEqualTo(
                new TutoringDetailResponse.Makeup(501L, MakeupRequestStatus.SENT, null, null, true));
        then(makeupRequestRepository).should().findOpenByTutoringId(TUTORING_ID, Set.of(MakeupRequestStatus.SENT,
                MakeupRequestStatus.OTHER_DATE_REQUESTED, MakeupRequestStatus.SELECTED));
    }

    @Test
    @DisplayName("날짜가 정해진 보강은 예정 보강 회차의 날짜 · 시각을 주고, 이미 지난 보강은 건너뛴다")
    void 보강_선택됨() {
        // given — 최신(id 큰) 요청부터
        MakeupRequest upcomingSelected = withId(makeupRequest(), 502L);
        upcomingSelected.select(participants.get(0),
                Session.scheduleMakeup(tutoring, TODAY.plusDays(4), LocalTime.of(20, 0), LocalTime.of(21, 30)),
                NOW.minusHours(1));
        MakeupRequest pastSelected = withId(makeupRequest(), 501L);
        pastSelected.select(participants.get(0),
                Session.scheduleMakeup(tutoring, TODAY.minusDays(1), LocalTime.of(20, 0), LocalTime.of(21, 30)),
                NOW.minusDays(5));
        given(makeupRequestRepository.findOpenByTutoringId(any(), anyCollection()))
                .willReturn(List.of(pastSelected));

        // when — 지난 보강만 있으면 없음
        TutoringDetailResponse onlyPast = tutoringDetailService.get(TEACHER_ID, TUTORING_ID);
        given(makeupRequestRepository.findOpenByTutoringId(any(), anyCollection()))
                .willReturn(List.of(upcomingSelected, pastSelected));
        TutoringDetailResponse withUpcoming = tutoringDetailService.get(TEACHER_ID, TUTORING_ID);

        // then
        assertThat(onlyPast.upcoming().makeup()).isNull();
        assertThat(withUpcoming.upcoming().makeup()).isEqualTo(new TutoringDetailResponse.Makeup(502L,
                MakeupRequestStatus.SELECTED, TODAY.plusDays(4), LocalTime.of(20, 0), false));
    }

    // ===== 픽스처 =====

    private void givenTutoringData() {
        given(tutoringRepository.findById(TUTORING_ID)).willAnswer(invocation -> Optional.of(tutoring));
        CycleTimeline timeline = mock(CycleTimeline.class);
        given(timeline.currentCycleNo()).willReturn(2);
        given(timeline.recognizedCount()).willReturn(5);
        given(timeline.settlementSessionCount()).willReturn(8);
        given(lessonCalendar.timelines(any())).willReturn(Map.of(TUTORING_ID, timeline));
        given(lessonCalendar.lessonsOf(any(), any(), any())).willReturn(List.of());
        given(tutoringPolicyRepository.findAllByTutoringId(TUTORING_ID))
                .willReturn(List.of(withId(policy(1, 360_000), 77L)));
        given(tutoringScheduleRepository.findEffectiveIn(List.of(TUTORING_ID), TODAY, TODAY)).willReturn(List.of(
                withId(schedule(3), 8L), withId(schedule(1), 7L)));
        TutoringSetting setting = setting();
        given(tutoringSettingRepository.findById(TUTORING_ID)).willReturn(Optional.of(setting));
        given(textbookRepository.findAllByTutoringIdOrderById(TUTORING_ID)).willReturn(List.of());
        given(sessionProgressRepository.findPositionsBefore(anyLong(), any())).willReturn(List.of());
        given(participantRepository.findAllByTutoringIdAndRemovedAtIsNullOrderById(TUTORING_ID))
                .willAnswer(invocation -> List.copyOf(participants));
        given(makeupRequestRepository.findOpenByTutoringId(any(), anyCollection())).willReturn(List.of());
    }

    private static void assertErrorCode(org.assertj.core.api.ThrowableAssert.ThrowingCallable call, String code) {
        assertThatThrownBy(call)
                .isInstanceOf(ProjectException.class)
                .extracting(e -> ((ProjectException) e).getErrorCode().getCode())
                .isEqualTo(code);
    }

    private static Tutoring tutoring(Long teacherId, int gradeLevel) {
        TeacherProfile teacher = withId(TeacherProfile.create(
                User.createTeacher(Provider.KAKAO, "kakao-" + teacherId, "teacher@sudam.app"), "한서윤",
                List.of(Subject.ENGLISH), null), teacherId);
        return withId(Tutoring.builder().teacher(teacher).subjects(List.of(Subject.ENGLISH))
                .studentName("윤서아").gradeLevel(gradeLevel).gradeSchoolYear(2026).build(), TUTORING_ID);
    }

    private Participant parent(Long id, ParticipantLabel label, NotificationConsent consent) {
        Participant parent = withId(Participant.createParent(tutoring, label, "0100000000" + id % 10), id);
        ReflectionTestUtils.setField(parent, "notificationConsent", consent);
        parent.issueLinkToken("token-" + id, NOW);
        return parent;
    }

    private TutoringPolicy policy(int effectiveCycleNo, int tuitionFee) {
        // 저장값 '국민은행'은 은행 목록 표시 이름 '국민'으로 바꿔 준다.
        return TutoringPolicy.builder().tutoring(tutoring).effectiveCycleNo(effectiveCycleNo)
                .settlementSessionCnt(8).paymentTiming(PaymentTiming.PREPAID).tuitionFee(tuitionFee)
                .bankCode("004").bankName("국민은행").accountNumber("123456-78-901492").accountHolder("한서윤").build();
    }

    private TutoringSchedule schedule(int dayOfWeek) {
        return TutoringSchedule.builder().tutoring(tutoring).dayOfWeek(dayOfWeek).startTime(LocalTime.of(18, 0))
                .endTime(LocalTime.of(19, 30)).effectiveFrom(TODAY.minusDays(30)).build();
    }

    private TutoringSetting setting() {
        TutoringSetting setting = mock(TutoringSetting.class);
        given(setting.getParentUpdateFrequency()).willReturn(ParentUpdateFrequency.EVERY_SESSION);
        given(setting.isHomeworkNotifyEnabled()).willReturn(true);
        given(setting.isUnpaidReminderEnabled()).willReturn(false);
        given(setting.getPresetType()).willReturn(PresetType.THOROUGH);
        return setting;
    }

    private Textbook textbook(String name, int startPosition) {
        return Textbook.builder().tutoring(tutoring).name(name).progressUnit(ProgressUnit.UNIT)
                .startPosition(startPosition).build();
    }

    private MakeupRequest makeupRequest() {
        Session canceled = Session.cancelRegular(tutoring, null, null, TODAY.minusDays(2), CancelReason.TEACHER,
                false, NOW.minusDays(3));
        return MakeupRequest.send(canceled, List.of(
                new MakeupCandidate(TODAY.plusDays(4), LocalTime.of(20, 0), LocalTime.of(21, 30))), NOW.minusDays(2));
    }

    private LessonSlot slot(LocalDate date, int startHour, SessionStatus status, SessionType type) {
        return new LessonSlot(TUTORING_ID, null, 7L, date, date, LocalTime.of(startHour, 0),
                LocalTime.of(startHour, 0).plusMinutes(90), type, status, null, null, false);
    }

    private static <T> T withId(T entity, Long id) {
        ReflectionTestUtils.setField(entity, "id", id);
        return entity;
    }
}
