package com.sudam.domain.share.service;

import com.sudam.domain.cycle.entity.Cycle;
import com.sudam.domain.invoice.entity.Invoice;
import com.sudam.domain.invoice.entity.InvoiceSnapshot;
import com.sudam.domain.invoice.enums.InvoiceKind;
import com.sudam.domain.invoice.repository.InvoiceRepository;
import com.sudam.domain.makeup.entity.MakeupCandidate;
import com.sudam.domain.makeup.entity.MakeupRequest;
import com.sudam.domain.makeup.enums.MakeupRequestStatus;
import com.sudam.domain.makeup.repository.MakeupRequestRepository;
import com.sudam.domain.participant.entity.Participant;
import com.sudam.domain.participant.enums.NotificationConsent;
import com.sudam.domain.participant.enums.ParticipantLabel;
import com.sudam.domain.participant.enums.ParticipantRole;
import com.sudam.domain.participant.repository.ParticipantRepository;
import com.sudam.domain.record.entity.SessionRecord;
import com.sudam.domain.record.enums.HomeworkResult;
import com.sudam.domain.record.enums.Understanding;
import com.sudam.domain.record.repository.SessionRecordRepository;
import com.sudam.domain.report.entity.SettlementReport;
import com.sudam.domain.report.repository.SettlementReportRepository;
import com.sudam.domain.session.entity.Session;
import com.sudam.domain.session.enums.CancelReason;
import com.sudam.domain.share.dto.request.CreateShareRequest;
import com.sudam.domain.share.dto.response.ShareHistoryItemResponse;
import com.sudam.domain.share.dto.response.ShareHistoryResponse;
import com.sudam.domain.share.dto.response.ShareResponse;
import com.sudam.domain.share.dto.response.ShareSentResponse;
import com.sudam.domain.share.entity.LinkShare;
import com.sudam.domain.share.enums.ShareChannel;
import com.sudam.domain.share.enums.ShareHistoryTab;
import com.sudam.domain.share.enums.ShareKind;
import com.sudam.domain.share.enums.ShareSourceType;
import com.sudam.domain.share.enums.ShareStatus;
import com.sudam.domain.share.repository.LinkShareRepository;
import com.sudam.domain.share.service.message.InviteShareMessageStrategy;
import com.sudam.domain.share.service.message.InvoiceShareMessageStrategy;
import com.sudam.domain.share.service.message.MakeupShareMessageStrategy;
import com.sudam.domain.share.service.message.ReportShareMessageStrategy;
import com.sudam.domain.share.service.message.SessionRecordShareMessageStrategy;
import com.sudam.domain.share.service.message.ShareRecipientFinder;
import com.sudam.domain.tutoring.entity.Tutoring;
import com.sudam.domain.tutoring.entity.TutoringPolicy;
import com.sudam.domain.tutoring.enums.PaymentTiming;
import com.sudam.domain.tutoring.entity.TutoringSetting;
import com.sudam.domain.tutoring.repository.TutoringSettingRepository;
import com.sudam.domain.user.entity.TeacherProfile;
import com.sudam.domain.user.entity.User;
import com.sudam.domain.user.enums.Provider;
import com.sudam.domain.user.enums.Subject;
import com.sudam.global.exception.ProjectException;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;

@ExtendWith(MockitoExtension.class)
@DisplayName("ShareService 카카오톡 공유 정보 생성")
class ShareServiceTest {

    private static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");
    private static final LocalDateTime NOW = LocalDateTime.of(2026, 10, 1, 21, 0);
    private static final Clock CLOCK = Clock.fixed(NOW.atZone(SEOUL).toInstant(), SEOUL);
    private static final Long TEACHER_ID = 1L;
    private static final Long OTHER_TEACHER_ID = 2L;
    private static final Long REPORT_ID = 21L;
    private static final Long INVOICE_ID = 12L;
    private static final Long SESSION_ID = 301L;
    private static final Long PARENT_ID = 31L;
    private static final Long MAKEUP_REQUEST_ID = 41L;
    private static final String TOKEN = "mother-token";

    @Mock private SettlementReportRepository settlementReportRepository;
    @Mock private InvoiceRepository invoiceRepository;
    @Mock private SessionRecordRepository sessionRecordRepository;
    @Mock private MakeupRequestRepository makeupRequestRepository;
    @Mock private ParticipantRepository participantRepository;
    @Mock private LinkShareRepository linkShareRepository;
    @Mock private TutoringSettingRepository tutoringSettingRepository;

    private ShareService shareService;
    private Tutoring tutoring;
    private Participant parent;

    @BeforeEach
    void setUp() {
        // 전략은 Mock이 아닌 실제 객체로 넣어 리팩토링 전과 같은 기대값으로 검증한다.
        ShareRecipientFinder recipientFinder = new ShareRecipientFinder(participantRepository);
        ShareLinkFactory linkFactory = new ShareLinkFactory("https://sudam.app");
        shareService = new ShareService(List.of(
                new ReportShareMessageStrategy(settlementReportRepository, invoiceRepository, recipientFinder, linkFactory),
                new InvoiceShareMessageStrategy(invoiceRepository, recipientFinder, linkFactory),
                new SessionRecordShareMessageStrategy(sessionRecordRepository, recipientFinder, linkFactory,
                        tutoringSettingRepository, CLOCK),
                new InviteShareMessageStrategy(participantRepository, recipientFinder, linkFactory, CLOCK),
                new MakeupShareMessageStrategy(makeupRequestRepository, recipientFinder, linkFactory)),
                linkShareRepository, invoiceRepository, CLOCK);
        TeacherProfile teacher = withId(TeacherProfile.create(
                User.createTeacher(Provider.KAKAO, "kakao-1", "teacher@sudam.app"),
                "한서윤", List.of(Subject.ENGLISH), null), TEACHER_ID);
        tutoring = withId(Tutoring.builder().teacher(teacher).subjects(List.of(Subject.ENGLISH))
                .studentName("윤서아").gradeLevel(9).gradeSchoolYear(2026).build(), 10L);
        parent = withId(Participant.createParent(tutoring, ParticipantLabel.MOTHER, "01000000002"), PARENT_ID);
        parent.issueLinkToken(TOKEN, NOW.minusDays(30));
    }

    @Nested
    @DisplayName("SETTLEMENT_REPORT")
    class SettlementReportShare {

        @Test
        @DisplayName("확인한 리포트면 학부모 리포트 URL과 수업 · 숙제 · 함께 보낸 청구로 만든 메시지를 돌려주고 REQUESTED를 남긴다")
        void 리포트_공유() {
            // given
            SettlementReport report = reviewedReport(88);
            given(settlementReportRepository.findWithTutoringById(REPORT_ID)).willReturn(Optional.of(report));
            given(participantRepository.findById(PARENT_ID)).willReturn(Optional.of(parent));
            given(invoiceRepository.findActiveByReportIdAndTeacherId(REPORT_ID, TEACHER_ID))
                    .willReturn(Optional.of(invoice(InvoiceKind.NEXT, 360_000)));
            givenSavedShareId(501L);

            // when
            ShareResponse response = shareService.create(TEACHER_ID,
                    new CreateShareRequest(ShareKind.SETTLEMENT_REPORT, REPORT_ID, PARENT_ID));

            // then
            assertThat(response).isEqualTo(new ShareResponse(501L,
                    "https://sudam.app/l/mother-token/reports/21",
                    "윤서아 학생 8회차 정산 리포트",
                    "수업 8/8회 · 숙제 수행률 88% · 다음 8회차 교육비 360,000원",
                    "링크로 보기"));
            LinkShare saved = savedShare();
            assertThat(saved.getKind()).isEqualTo(ShareKind.SETTLEMENT_REPORT);
            assertThat(saved.getSourceType()).isEqualTo(ShareSourceType.REPORT);
            assertThat(saved.getSourceId()).isEqualTo(REPORT_ID);
            assertThat(saved.getParticipant()).isSameAs(parent);
            assertThat(saved.getTutoring()).isSameAs(tutoring);
            assertThat(saved.getStatus()).isEqualTo(ShareStatus.REQUESTED);
            assertThat(saved.getRequestedAt()).isEqualTo(NOW);
            then(linkShareRepository).should().dismissRequested(ShareKind.SETTLEMENT_REPORT, ShareSourceType.REPORT,
                    REPORT_ID, PARENT_ID);
        }

        @Test
        @DisplayName("수업 종료로 정산 회차를 다 채우지 못한 리포트는 제목에 진행한 회차를 쓴다 (링크의 'N회차 수업을 모두 마무리'와 같은 숫자)")
        void 중간_종료_리포트_제목() {
            // given
            SettlementReport report = withId(SettlementReport.builder().tutoring(tutoring)
                    .cycle(withId(Cycle.open(tutoring, 1, LocalDateTime.of(2026, 9, 1, 0, 0)), 88L))
                    .completedCount(1).targetCount(4).canceledCount(0).homeworkRate(null)
                    .understandingHigh(0).understandingMedium(1).understandingLow(0).build(), REPORT_ID);
            report.reviewComment("이번 달 서아는 …", NOW.minusHours(1));
            given(settlementReportRepository.findWithTutoringById(REPORT_ID)).willReturn(Optional.of(report));
            given(participantRepository.findById(PARENT_ID)).willReturn(Optional.of(parent));
            given(invoiceRepository.findActiveByReportIdAndTeacherId(REPORT_ID, TEACHER_ID))
                    .willReturn(Optional.empty());
            givenSavedShareId(503L);

            // when
            ShareResponse response = shareService.create(TEACHER_ID,
                    new CreateShareRequest(ShareKind.SETTLEMENT_REPORT, REPORT_ID, PARENT_ID));

            // then
            assertThat(response.title()).isEqualTo("윤서아 학생 1회차 정산 리포트");
            assertThat(response.description()).isEqualTo("수업 1/4회");
        }

        @Test
        @DisplayName("숙제 결과와 함께 보낸 청구가 없으면 설명은 수업 회차만 담는다")
        void 숙제_청구_없음() {
            // given
            given(settlementReportRepository.findWithTutoringById(REPORT_ID))
                    .willReturn(Optional.of(reviewedReport(null)));
            given(participantRepository.findById(PARENT_ID)).willReturn(Optional.of(parent));
            given(invoiceRepository.findActiveByReportIdAndTeacherId(REPORT_ID, TEACHER_ID))
                    .willReturn(Optional.empty());
            givenSavedShareId(502L);

            // when
            ShareResponse response = shareService.create(TEACHER_ID,
                    new CreateShareRequest(ShareKind.SETTLEMENT_REPORT, REPORT_ID, PARENT_ID));

            // then
            assertThat(response.description()).isEqualTo("수업 8/8회");
        }

        @Test
        @DisplayName("코멘트를 확인하기 전이면 REPORT409_2이고 공유 기록을 남기지 않는다")
        void 확인_전_리포트() {
            // given
            SettlementReport report = report(88);
            given(settlementReportRepository.findWithTutoringById(REPORT_ID)).willReturn(Optional.of(report));

            // when & then
            assertErrorCode(() -> shareService.create(TEACHER_ID,
                    new CreateShareRequest(ShareKind.SETTLEMENT_REPORT, REPORT_ID, PARENT_ID)), "REPORT409_2");
            then(linkShareRepository).should(never()).save(any());
        }

        @Test
        @DisplayName("다른 선생님의 리포트면 REPORT404_1")
        void 남의_리포트() {
            // given
            given(settlementReportRepository.findWithTutoringById(REPORT_ID))
                    .willReturn(Optional.of(reviewedReport(88)));

            // when & then
            assertErrorCode(() -> shareService.create(OTHER_TEACHER_ID,
                    new CreateShareRequest(ShareKind.SETTLEMENT_REPORT, REPORT_ID, PARENT_ID)), "REPORT404_1");
        }
    }

    @Nested
    @DisplayName("PAYMENT_RESEND")
    class PaymentResendShare {

        @Test
        @DisplayName("입금 대기 청구면 학부모 교육비 URL과 청구 이름 · 금액 메시지를 돌려준다")
        void 입금_대기_다시_안내() {
            // given
            Invoice invoice = invoice(InvoiceKind.NEXT, 360_000);
            given(invoiceRepository.findById(INVOICE_ID)).willReturn(Optional.of(invoice));
            given(participantRepository.findById(PARENT_ID)).willReturn(Optional.of(parent));
            givenSavedShareId(601L);

            // when
            ShareResponse response = shareService.create(TEACHER_ID,
                    new CreateShareRequest(ShareKind.PAYMENT_RESEND, INVOICE_ID, PARENT_ID));

            // then
            assertThat(response).isEqualTo(new ShareResponse(601L,
                    "https://sudam.app/l/mother-token/invoices/12",
                    "윤서아 학생 교육비 안내",
                    "다음 8회차 교육비 360,000원",
                    "교육비 보기"));
            assertThat(savedShare().getSourceType()).isEqualTo(ShareSourceType.INVOICE);
        }

        @Test
        @DisplayName("일부 입금이면 남은 금액을 덧붙인다")
        void 일부_입금() {
            // given
            Invoice invoice = invoice(InvoiceKind.NEXT, 360_000);
            invoice.recordPayment(120_000, NOW.minusDays(1));
            given(invoiceRepository.findById(INVOICE_ID)).willReturn(Optional.of(invoice));
            given(participantRepository.findById(PARENT_ID)).willReturn(Optional.of(parent));
            givenSavedShareId(602L);

            // when
            ShareResponse response = shareService.create(TEACHER_ID,
                    new CreateShareRequest(ShareKind.PAYMENT_RESEND, INVOICE_ID, PARENT_ID));

            // then
            assertThat(response.description()).isEqualTo("다음 8회차 교육비 360,000원 · 남은 금액 240,000원");
        }

        @Test
        @DisplayName("입금 완료된 청구면 INVOICE409_3")
        void 완납() {
            // given
            Invoice invoice = invoice(InvoiceKind.NEXT, 360_000);
            invoice.recordPayment(null, NOW.minusDays(1));
            given(invoiceRepository.findById(INVOICE_ID)).willReturn(Optional.of(invoice));

            // when & then
            assertErrorCode(() -> shareService.create(TEACHER_ID,
                    new CreateShareRequest(ShareKind.PAYMENT_RESEND, INVOICE_ID, PARENT_ID)), "INVOICE409_3");
        }
    }

    @Nested
    @DisplayName("LESSON_UPDATE · HOMEWORK")
    class SessionRecordShare {

        @Test
        @DisplayName("근황은 학부모 수업 근황 화면 링크 · [근황 보기] 버튼과 이해도 · 지난 숙제 · 다음 숙제로 만든 메시지(비공개인 관찰 메모는 뺀다)를 돌려주고 SESSION 원인으로 REQUESTED를 남긴다")
        void 근황_공유() {
            // given
            given(sessionRecordRepository.findWithTutoringBySessionId(SESSION_ID))
                    .willReturn(Optional.of(sessionRecord(Understanding.HIGH, HomeworkResult.DONE, "수학익힘 32~35쪽")));
            given(participantRepository.findById(PARENT_ID)).willReturn(Optional.of(parent));
            givenSavedShareId(701L);

            // when
            ShareResponse response = shareService.create(TEACHER_ID,
                    new CreateShareRequest(ShareKind.LESSON_UPDATE, SESSION_ID, PARENT_ID));

            // then
            assertThat(response).isEqualTo(new ShareResponse(701L,
                    "https://sudam.app/l/mother-token/sessions/301/lesson-update",
                    "윤서아 학생 오늘 수업 근황",
                    "이해도 상 · 지난 숙제 완료 · 다음 숙제 수학익힘 32~35쪽",
                    "근황 보기"));
            LinkShare saved = savedShare();
            assertThat(saved.getKind()).isEqualTo(ShareKind.LESSON_UPDATE);
            assertThat(saved.getSourceType()).isEqualTo(ShareSourceType.SESSION);
            assertThat(saved.getSourceId()).isEqualTo(SESSION_ID);
            assertThat(saved.getStatus()).isEqualTo(ShareStatus.REQUESTED);
            then(linkShareRepository).should().dismissRequested(ShareKind.LESSON_UPDATE, ShareSourceType.SESSION,
                    SESSION_ID, PARENT_ID);
        }

        @Test
        @DisplayName("지난 숙제 결과 · 다음 숙제가 없으면 근황 설명은 이해도만 담는다")
        void 근황_값_없음() {
            // given
            given(sessionRecordRepository.findWithTutoringBySessionId(SESSION_ID))
                    .willReturn(Optional.of(sessionRecord(Understanding.MEDIUM, null, null, null)));
            given(participantRepository.findById(PARENT_ID)).willReturn(Optional.of(parent));
            givenSavedShareId(702L);

            // when
            ShareResponse response = shareService.create(TEACHER_ID,
                    new CreateShareRequest(ShareKind.LESSON_UPDATE, SESSION_ID, PARENT_ID));

            // then
            assertThat(response.description()).isEqualTo("이해도 중");
        }

        @Test
        @DisplayName("숙제는 다음 숙제 화면 링크 · [숙제 보기] 버튼과 선생님 이름 · 다음 숙제로 만든 설명을 돌려주고 HOMEWORK 종류로 이전 REQUESTED를 정리한다")
        void 숙제_공유() {
            // given
            given(sessionRecordRepository.findWithTutoringBySessionId(SESSION_ID))
                    .willReturn(Optional.of(sessionRecord(Understanding.HIGH, HomeworkResult.DONE, "수학익힘 32~35쪽")));
            given(participantRepository.findById(PARENT_ID)).willReturn(Optional.of(parent));
            givenSavedShareId(703L);

            // when
            ShareResponse response = shareService.create(TEACHER_ID,
                    new CreateShareRequest(ShareKind.HOMEWORK, SESSION_ID, PARENT_ID));

            // then
            assertThat(response).isEqualTo(new ShareResponse(703L,
                    "https://sudam.app/l/mother-token/sessions/301/homework",
                    "다음 숙제",
                    "한서윤 선생님 · 수학익힘 32~35쪽 다음 수업 전까지 해오세요.",
                    "숙제 보기"));
            assertThat(savedShare().getKind()).isEqualTo(ShareKind.HOMEWORK);
            then(linkShareRepository).should().dismissRequested(ShareKind.HOMEWORK, ShareSourceType.SESSION,
                    SESSION_ID, PARENT_ID);
        }

        @Test
        @DisplayName("다음 숙제가 빈 회차로 HOMEWORK를 요청하면 SHARE409_2이고 공유 기록을 남기지 않는다")
        void 숙제_없음() {
            // given
            given(sessionRecordRepository.findWithTutoringBySessionId(SESSION_ID))
                    .willReturn(Optional.of(sessionRecord(Understanding.HIGH, null, " ")));

            // when & then
            assertErrorCode(() -> shareService.create(TEACHER_ID,
                    new CreateShareRequest(ShareKind.HOMEWORK, SESSION_ID, PARENT_ID)), "SHARE409_2");
            then(linkShareRepository).should(never()).save(any());
        }

        @Test
        @DisplayName("회차가 없거나 기록되지 않은 회차면 SHARE404_2")
        void 기록_없음() {
            // given
            given(sessionRecordRepository.findWithTutoringBySessionId(SESSION_ID)).willReturn(Optional.empty());

            // when & then
            assertErrorCode(() -> shareService.create(TEACHER_ID,
                    new CreateShareRequest(ShareKind.LESSON_UPDATE, SESSION_ID, PARENT_ID)), "SHARE404_2");
        }

        @Test
        @DisplayName("남의 과외 회차면 SHARE404_2")
        void 남의_회차() {
            // given
            given(sessionRecordRepository.findWithTutoringBySessionId(SESSION_ID))
                    .willReturn(Optional.of(sessionRecord(Understanding.HIGH, null, "수학익힘 32~35쪽")));

            // when & then
            assertErrorCode(() -> shareService.create(OTHER_TEACHER_ID,
                    new CreateShareRequest(ShareKind.LESSON_UPDATE, SESSION_ID, PARENT_ID)), "SHARE404_2");
        }
    }

    @Nested
    @DisplayName("INVITE · INVITE_RESEND")
    class InviteShare {

        private static final String INVITE_DESCRIPTION = "한서윤 선생님이 윤서아 학생 과외에 초대했습니다. "
                + "첫 수업 전에 수업 계획서를 확인해주세요. 회차, 근황, 일정, 교육비를 여기서 확인하세요.";

        @Test
        @DisplayName("sourceId 없이 초대하면 링크 루트 URL과 초대 메시지를 돌려주고 원인 없이(NULL) REQUESTED를 남긴다")
        void 초대_공유() {
            // given
            given(participantRepository.findById(PARENT_ID)).willReturn(Optional.of(parent));
            givenSavedShareId(801L);

            // when
            ShareResponse response = shareService.create(TEACHER_ID,
                    new CreateShareRequest(ShareKind.INVITE, null, PARENT_ID));

            // then
            assertThat(response).isEqualTo(new ShareResponse(801L,
                    "https://sudam.app/l/mother-token",
                    "과외 초대",
                    INVITE_DESCRIPTION,
                    "수업계획서 보기"));
            LinkShare saved = savedShare();
            assertThat(saved.getKind()).isEqualTo(ShareKind.INVITE);
            assertThat(saved.getSourceType()).isNull();
            assertThat(saved.getSourceId()).isNull();
            assertThat(saved.getStatus()).isEqualTo(ShareStatus.REQUESTED);
            then(linkShareRepository).should().dismissRequested(ShareKind.INVITE, null, null, PARENT_ID);
        }

        @Test
        @DisplayName("이미 초대를 수락한 학부모에게도 초대 다시를 만들 수 있고, 보낸 sourceId는 무시한다")
        void 수락한_학부모_초대_다시() {
            // given
            ReflectionTestUtils.setField(parent, "notificationConsent", NotificationConsent.AGREED);
            given(participantRepository.findById(PARENT_ID)).willReturn(Optional.of(parent));
            givenSavedShareId(802L);

            // when
            ShareResponse response = shareService.create(TEACHER_ID,
                    new CreateShareRequest(ShareKind.INVITE_RESEND, 5L, PARENT_ID));

            // then
            assertThat(response.description()).isEqualTo(INVITE_DESCRIPTION);
            LinkShare saved = savedShare();
            assertThat(saved.getKind()).isEqualTo(ShareKind.INVITE_RESEND);
            assertThat(saved.getSourceId()).isNull();
            then(linkShareRepository).should().dismissRequested(ShareKind.INVITE_RESEND, null, null, PARENT_ID);
        }

        @Test
        @DisplayName("다른 선생님 과외의 학부모면 SHARE404_1이고 공유 기록을 남기지 않는다")
        void 남의_과외_초대() {
            // given
            given(participantRepository.findById(PARENT_ID)).willReturn(Optional.of(parent));

            // when & then
            assertErrorCode(() -> shareService.create(OTHER_TEACHER_ID,
                    new CreateShareRequest(ShareKind.INVITE, null, PARENT_ID)), "SHARE404_1");
            then(linkShareRepository).should(never()).save(any());
        }
    }

    @Nested
    @DisplayName("MAKEUP")
    class MakeupShare {

        @Test
        @DisplayName("초대 수락 전 학부모에게도 보강 링크 URL과 휴강 회차 날짜로 만든 메시지를 돌려주고 MAKEUP_REQUEST 원인으로 REQUESTED를 남긴다")
        void 보강_공유() {
            // given
            given(makeupRequestRepository.findWithTutoringById(MAKEUP_REQUEST_ID)).willReturn(Optional.of(makeupRequest()));
            given(participantRepository.findById(PARENT_ID)).willReturn(Optional.of(parent));
            givenSavedShareId(901L);

            // when
            ShareResponse response = shareService.create(TEACHER_ID,
                    new CreateShareRequest(ShareKind.MAKEUP, MAKEUP_REQUEST_ID, PARENT_ID));

            // then
            assertThat(response).isEqualTo(new ShareResponse(901L,
                    "https://sudam.app/l/mother-token/makeup-requests/41",
                    "보강 날짜를 골라주세요",
                    "10월 8일 (목) 수업이 선생님 사정으로 휴강되었습니다. 편한 보강 날짜를 선택해주세요.",
                    "날짜 고르기"));
            LinkShare saved = savedShare();
            assertThat(saved.getKind()).isEqualTo(ShareKind.MAKEUP);
            assertThat(saved.getSourceType()).isEqualTo(ShareSourceType.MAKEUP_REQUEST);
            assertThat(saved.getSourceId()).isEqualTo(MAKEUP_REQUEST_ID);
            assertThat(saved.getStatus()).isEqualTo(ShareStatus.REQUESTED);
            then(linkShareRepository).should().dismissRequested(ShareKind.MAKEUP, ShareSourceType.MAKEUP_REQUEST,
                    MAKEUP_REQUEST_ID, PARENT_ID);
        }

        @Test
        @DisplayName("학부모가 이미 고른 보강 요청도 공유 정보를 만든다 (선택 여부는 학부모가 링크를 열 때 막는다)")
        void 선택된_요청도_공유() {
            // given
            MakeupRequest selected = makeupRequest();
            ReflectionTestUtils.setField(selected, "status", MakeupRequestStatus.SELECTED);
            given(makeupRequestRepository.findWithTutoringById(MAKEUP_REQUEST_ID)).willReturn(Optional.of(selected));
            given(participantRepository.findById(PARENT_ID)).willReturn(Optional.of(parent));
            givenSavedShareId(902L);

            // when
            ShareResponse response = shareService.create(TEACHER_ID,
                    new CreateShareRequest(ShareKind.MAKEUP, MAKEUP_REQUEST_ID, PARENT_ID));

            // then
            assertThat(response.shareId()).isEqualTo(902L);
        }

        @Test
        @DisplayName("다른 선생님 과외의 보강 요청이면 MAKEUP404_2이고 공유 기록을 남기지 않는다")
        void 남의_보강_요청() {
            // given
            given(makeupRequestRepository.findWithTutoringById(MAKEUP_REQUEST_ID)).willReturn(Optional.of(makeupRequest()));

            // when & then
            assertErrorCode(() -> shareService.create(OTHER_TEACHER_ID,
                    new CreateShareRequest(ShareKind.MAKEUP, MAKEUP_REQUEST_ID, PARENT_ID)), "MAKEUP404_2");
            then(linkShareRepository).should(never()).save(any());
        }
    }

    @Nested
    @DisplayName("FIRST_INVOICE")
    class FirstInvoiceShare {

        @Test
        @DisplayName("첫 청구면 학부모 교육비 URL과 첫 교육비 안내 메시지를 돌려주고 INVOICE 원인으로 REQUESTED를 남긴다")
        void 첫_교육비_안내() {
            // given
            given(invoiceRepository.findById(INVOICE_ID)).willReturn(Optional.of(invoice(InvoiceKind.FIRST, 360_000)));
            given(participantRepository.findById(PARENT_ID)).willReturn(Optional.of(parent));
            givenSavedShareId(901L);

            // when
            ShareResponse response = shareService.create(TEACHER_ID,
                    new CreateShareRequest(ShareKind.FIRST_INVOICE, INVOICE_ID, PARENT_ID));

            // then
            assertThat(response).isEqualTo(new ShareResponse(901L,
                    "https://sudam.app/l/mother-token/invoices/12",
                    "첫 교육비 안내",
                    "윤서아 학생 첫 8회차 교육비 360,000원 · 입금 계좌",
                    "계좌 보기"));
            LinkShare saved = savedShare();
            assertThat(saved.getKind()).isEqualTo(ShareKind.FIRST_INVOICE);
            assertThat(saved.getSourceType()).isEqualTo(ShareSourceType.INVOICE);
            assertThat(saved.getSourceId()).isEqualTo(INVOICE_ID);
        }

        @Test
        @DisplayName("다음 청구(NEXT)면 SHARE409_3이고 공유 기록을 남기지 않는다")
        void 첫_청구_아님() {
            // given
            given(invoiceRepository.findById(INVOICE_ID)).willReturn(Optional.of(invoice(InvoiceKind.NEXT, 360_000)));

            // when & then
            assertErrorCode(() -> shareService.create(TEACHER_ID,
                    new CreateShareRequest(ShareKind.FIRST_INVOICE, INVOICE_ID, PARENT_ID)), "SHARE409_3");
            then(linkShareRepository).should(never()).save(any());
        }
    }

    @Nested
    @DisplayName("받는 사람 · 요청 검증")
    class Recipient {

        @Test
        @DisplayName("다른 과외의 참여자면 SHARE404_1")
        void 다른_과외_참여자() {
            // given
            Tutoring other = withId(Tutoring.builder().subjects(List.of(Subject.ENGLISH)).studentName("박지후")
                    .gradeLevel(8).gradeSchoolYear(2026).build(), 11L);
            Participant otherParent = withId(Participant.createParent(other, ParticipantLabel.MOTHER, "01000000001"),
                    PARENT_ID);
            otherParent.issueLinkToken("other", NOW);
            given(invoiceRepository.findById(INVOICE_ID)).willReturn(Optional.of(invoice(InvoiceKind.NEXT, 360_000)));
            given(participantRepository.findById(PARENT_ID)).willReturn(Optional.of(otherParent));

            // when & then
            assertErrorCode(() -> shareService.create(TEACHER_ID,
                    new CreateShareRequest(ShareKind.PAYMENT_RESEND, INVOICE_ID, PARENT_ID)), "SHARE404_1");
        }

        @Test
        @DisplayName("링크 토큰이 없는(폐기된) 학부모면 SHARE404_1")
        void 링크_없음() {
            // given
            parent.revokeLinkToken();
            given(invoiceRepository.findById(INVOICE_ID)).willReturn(Optional.of(invoice(InvoiceKind.NEXT, 360_000)));
            given(participantRepository.findById(PARENT_ID)).willReturn(Optional.of(parent));

            // when & then
            assertErrorCode(() -> shareService.create(TEACHER_ID,
                    new CreateShareRequest(ShareKind.PAYMENT_RESEND, INVOICE_ID, PARENT_ID)), "SHARE404_1");
        }

        @Test
        @DisplayName("수신을 거부한 학부모면 SHARE409_1이고 공유 기록을 남기지 않는다")
        void 수신_거부() {
            // given
            ReflectionTestUtils.setField(parent, "notificationConsent", NotificationConsent.REJECTED);
            given(invoiceRepository.findById(INVOICE_ID)).willReturn(Optional.of(invoice(InvoiceKind.NEXT, 360_000)));
            given(participantRepository.findById(PARENT_ID)).willReturn(Optional.of(parent));

            // when & then
            assertErrorCode(() -> shareService.create(TEACHER_ID,
                    new CreateShareRequest(ShareKind.PAYMENT_RESEND, INVOICE_ID, PARENT_ID)), "SHARE409_1");
            then(linkShareRepository).should(never()).save(any());
        }

        @Test
        @DisplayName("공유 창을 쓰지 않는 종류(EVENT_SHARE)면 SHARE400_1")
        void 지원하지_않는_종류() {
            // when & then
            assertErrorCode(() -> shareService.create(TEACHER_ID,
                    new CreateShareRequest(ShareKind.EVENT_SHARE, 5L, PARENT_ID)), "SHARE400_1");
        }

        @Test
        @DisplayName("sourceId가 없으면 SHARE400_2")
        void sourceId_없음() {
            // when & then
            assertErrorCode(() -> shareService.create(TEACHER_ID,
                    new CreateShareRequest(ShareKind.SETTLEMENT_REPORT, null, PARENT_ID)), "SHARE400_2");
        }
    }

    @Nested
    @DisplayName("공유 보냄 처리 ([보냈어요])")
    class MarkSent {

        private static final Long SHARE_ID = 501L;

        @Test
        @DisplayName("내 REQUESTED 공유면 SENT로 바꾸고 고정 시각을 보낸 시각으로 돌려준다")
        void 보냄_처리() {
            // given
            LinkShare share = withId(LinkShare.request(parent, ShareKind.LESSON_UPDATE, ShareSourceType.SESSION,
                    SESSION_ID, NOW.minusMinutes(5)), SHARE_ID);
            given(linkShareRepository.findByIdAndTeacherId(SHARE_ID, TEACHER_ID)).willReturn(Optional.of(share));

            // when
            ShareSentResponse response = shareService.markSent(TEACHER_ID, SHARE_ID);

            // then
            assertThat(response).isEqualTo(new ShareSentResponse(SHARE_ID, ShareStatus.SENT, NOW));
            // 첫 교육비 안내가 아니면 청구를 건드리지 않는다.
            then(invoiceRepository).shouldHaveNoInteractions();
        }

        @Test
        @DisplayName("첫 교육비 안내(FIRST_INVOICE)를 보냄 처리하면 그 청구에 보낸 시각으로 첫 안내 시각을 남긴다")
        void 첫_교육비_안내_보냄_처리() {
            // given
            LinkShare share = withId(LinkShare.request(parent, ShareKind.FIRST_INVOICE, ShareSourceType.INVOICE,
                    INVOICE_ID, NOW.minusMinutes(5)), SHARE_ID);
            Invoice invoice = mock(Invoice.class);
            given(linkShareRepository.findByIdAndTeacherId(SHARE_ID, TEACHER_ID)).willReturn(Optional.of(share));
            given(invoiceRepository.findByIdForUpdate(INVOICE_ID)).willReturn(Optional.of(invoice));

            // when
            shareService.markSent(TEACHER_ID, SHARE_ID);

            // then
            then(invoice).should().markNotified(NOW);
        }

        @Test
        @DisplayName("공유 기록이 없거나 다른 선생님의 기록이면 SHARE404_3")
        void 없는_기록() {
            // given
            given(linkShareRepository.findByIdAndTeacherId(SHARE_ID, OTHER_TEACHER_ID)).willReturn(Optional.empty());

            // when & then
            assertErrorCode(() -> shareService.markSent(OTHER_TEACHER_ID, SHARE_ID), "SHARE404_3");
        }
    }

    @Nested
    @DisplayName("발송 기록 조회")
    class FindHistory {

        private static final Long SHARE_ID = 501L;
        private static final PageRequest FIRST_PAGE = PageRequest.of(0, 20);

        @ParameterizedTest
        @EnumSource(ShareHistoryTab.class)
        @DisplayName("탭마다 그 탭의 조회 쿼리를 첫 페이지 20건으로 부른다")
        void 탭별_쿼리(ShareHistoryTab tab) {
            // given
            // 탭마다 셋 중 하나만 불리므로 나머지 스텁이 쓰이지 않아도 실패하지 않게 lenient로 둔다.
            lenient().when(linkShareRepository.findSentHistory(TEACHER_ID, FIRST_PAGE)).thenReturn(Page.empty(FIRST_PAGE));
            lenient().when(linkShareRepository.findConfirmedHistory(TEACHER_ID, FIRST_PAGE))
                    .thenReturn(Page.empty(FIRST_PAGE));
            lenient().when(linkShareRepository.findNotSentHistory(TEACHER_ID, FIRST_PAGE))
                    .thenReturn(Page.empty(FIRST_PAGE));

            // when
            shareService.findHistory(TEACHER_ID, tab, 0, 20);

            // then
            then(linkShareRepository).should(tab == ShareHistoryTab.SENT ? times(1) : never())
                    .findSentHistory(TEACHER_ID, FIRST_PAGE);
            then(linkShareRepository).should(tab == ShareHistoryTab.CONFIRMED ? times(1) : never())
                    .findConfirmedHistory(TEACHER_ID, FIRST_PAGE);
            then(linkShareRepository).should(tab == ShareHistoryTab.NOT_SENT ? times(1) : never())
                    .findNotSentHistory(TEACHER_ID, FIRST_PAGE);
        }

        @Test
        @DisplayName("보냄 탭은 학생 이름 · 받는 사람 · 채널과 보낸 시각을 담고, 페이지 정보는 조회 결과 그대로다")
        void 보냄_탭_응답() {
            // given
            LinkShare share = withId(LinkShare.request(parent, ShareKind.LESSON_UPDATE, ShareSourceType.SESSION,
                    SESSION_ID, NOW.minusMinutes(5)), SHARE_ID);
            share.markSentByTeacher(NOW);
            given(linkShareRepository.findSentHistory(TEACHER_ID, FIRST_PAGE))
                    .willReturn(new PageImpl<>(List.of(share), FIRST_PAGE, 1));

            // when
            ShareHistoryResponse response = shareService.findHistory(TEACHER_ID, ShareHistoryTab.SENT, 0, 20);

            // then
            assertThat(response.items()).containsExactly(ShareHistoryItemResponse.builder()
                    .shareId(SHARE_ID).kind(ShareKind.LESSON_UPDATE).tutoringId(10L).studentName("윤서아")
                    .recipientRole(ParticipantRole.PARENT).recipientLabel(ParticipantLabel.MOTHER)
                    .channel(ShareChannel.KAKAO_SHARE).sharedAt(NOW).build());
            assertThat(response.page()).isZero();
            assertThat(response.size()).isEqualTo(20);
            assertThat(response.totalCount()).isEqualTo(1);
            assertThat(response.hasNext()).isFalse();
        }

        @Test
        @DisplayName("발송 전 탭은 보낸 시각이 없어 공유 창을 연 시각을 담는다")
        void 발송_전_탭_시각() {
            // given
            LinkShare share = withId(LinkShare.request(parent, ShareKind.HOMEWORK, ShareSourceType.SESSION,
                    SESSION_ID, NOW.minusMinutes(5)), SHARE_ID);
            given(linkShareRepository.findNotSentHistory(TEACHER_ID, FIRST_PAGE))
                    .willReturn(new PageImpl<>(List.of(share), FIRST_PAGE, 1));

            // when
            ShareHistoryResponse response = shareService.findHistory(TEACHER_ID, ShareHistoryTab.NOT_SENT, 0, 20);

            // then
            assertThat(response.items().getFirst().sharedAt()).isEqualTo(NOW.minusMinutes(5));
        }
    }

    @Test
    @DisplayName("같은 종류를 맡은 전략이 둘이면 생성할 때 IllegalStateException이 발생해 기동이 실패한다")
    void 같은_종류_전략_중복() {
        // given
        InviteShareMessageStrategy invite = new InviteShareMessageStrategy(participantRepository,
                new ShareRecipientFinder(participantRepository), new ShareLinkFactory("https://sudam.app"), CLOCK);

        // when & then
        assertThatThrownBy(() -> new ShareService(List.of(invite, invite), linkShareRepository, invoiceRepository,
                CLOCK))
                .isInstanceOf(IllegalStateException.class);
    }

    @Nested
    @DisplayName("학생 받는 사람 (#167)")
    class StudentRecipient {

        private static final Long STUDENT_ID = 32L;

        private Participant student;

        @BeforeEach
        void setUpStudent() {
            student = withId(Participant.createStudent(tutoring, "01000000003"), STUDENT_ID);
            student.issueLinkToken("student-token", NOW.minusDays(30));
        }

        @Test
        @DisplayName("학생에게 초대하면 학생 링크(/s/{token})와 학생용 문구 · '수업 보기' 버튼을 돌려준다")
        void 학생_초대() {
            // given
            given(participantRepository.findById(STUDENT_ID)).willReturn(Optional.of(student));
            givenSavedShareId(901L);

            // when
            ShareResponse response = shareService.create(TEACHER_ID,
                    new CreateShareRequest(ShareKind.INVITE, null, STUDENT_ID));

            // then
            assertThat(response).isEqualTo(new ShareResponse(901L,
                    "https://sudam.app/s/student-token",
                    "과외 초대",
                    "한서윤 선생님이 윤서아 학생 과외에 초대했습니다. 다음 수업 일정을 여기서 확인하세요.",
                    "수업 보기"));
        }

        @Test
        @DisplayName("숙제 알림이 켜져 있고 동의가 필요 없는 학년이면 학생에게 숙제를 학생 링크 아래 다음 숙제 화면으로 보낸다")
        void 학생_숙제() {
            // given
            givenHomeworkRecord();
            givenHomeworkNotify(true);
            givenSavedShareId(902L);

            // when
            ShareResponse response = shareService.create(TEACHER_ID,
                    new CreateShareRequest(ShareKind.HOMEWORK, SESSION_ID, STUDENT_ID));

            // then
            assertThat(response).isEqualTo(new ShareResponse(902L,
                    "https://sudam.app/s/student-token/sessions/301/homework",
                    "다음 숙제",
                    "한서윤 선생님 · 수학익힘 32~35쪽 다음 수업 전까지 해오세요.",
                    "숙제 보기"));
        }

        @Test
        @DisplayName("학생 숙제 알림이 꺼져 있으면 SHARE409_5이고 공유 기록을 남기지 않는다")
        void 학생_숙제_알림_꺼짐() {
            // given
            givenHomeworkRecord();
            givenHomeworkNotify(false);

            // when & then
            assertErrorCode(() -> shareService.create(TEACHER_ID,
                    new CreateShareRequest(ShareKind.HOMEWORK, SESSION_ID, STUDENT_ID)), "SHARE409_5");
            then(linkShareRepository).should(never()).save(any());
        }

        @Test
        @DisplayName("중2 이하 학생인데 보호자 동의가 없으면 SHARE409_5")
        void 학생_숙제_동의_없음() {
            // given
            ReflectionTestUtils.setField(tutoring, "gradeLevel", 8);
            givenHomeworkRecord();
            givenHomeworkNotify(true);

            // when & then
            assertErrorCode(() -> shareService.create(TEACHER_ID,
                    new CreateShareRequest(ShareKind.HOMEWORK, SESSION_ID, STUDENT_ID)), "SHARE409_5");
            then(linkShareRepository).should(never()).save(any());
        }

        @Test
        @DisplayName("중2 이하 학생도 보호자 동의가 있으면 숙제를 보낸다")
        void 학생_숙제_동의함() {
            // given
            ReflectionTestUtils.setField(tutoring, "gradeLevel", 8);
            ReflectionTestUtils.setField(student, "guardianConsentAt", NOW.minusDays(1));
            givenHomeworkRecord();
            givenHomeworkNotify(true);
            givenSavedShareId(903L);

            // when
            ShareResponse response = shareService.create(TEACHER_ID,
                    new CreateShareRequest(ShareKind.HOMEWORK, SESSION_ID, STUDENT_ID));

            // then
            assertThat(response.url()).isEqualTo("https://sudam.app/s/student-token/sessions/301/homework");
        }

        @Test
        @DisplayName("학생에게 근황을 보내면 SHARE404_1 (근황은 학부모만 받는다)")
        void 학생_근황() {
            // given
            givenHomeworkRecord();

            // when & then
            assertErrorCode(() -> shareService.create(TEACHER_ID,
                    new CreateShareRequest(ShareKind.LESSON_UPDATE, SESSION_ID, STUDENT_ID)), "SHARE404_1");
            then(linkShareRepository).should(never()).save(any());
        }

        private void givenHomeworkRecord() {
            given(sessionRecordRepository.findWithTutoringBySessionId(SESSION_ID))
                    .willReturn(Optional.of(sessionRecord(Understanding.HIGH, null, "수학익힘 32~35쪽")));
            given(participantRepository.findById(STUDENT_ID)).willReturn(Optional.of(student));
        }

        private void givenHomeworkNotify(boolean enabled) {
            given(tutoringSettingRepository.findById(tutoring.getId())).willReturn(Optional.of(
                    TutoringSetting.builder().tutoring(tutoring).homeworkNotifyEnabled(enabled).build()));
        }
    }

    private void givenSavedShareId(Long id) {
        given(linkShareRepository.save(any(LinkShare.class))).willAnswer(invocation -> withId(invocation.getArgument(0), id));
    }

    private LinkShare savedShare() {
        ArgumentCaptor<LinkShare> captor = ArgumentCaptor.forClass(LinkShare.class);
        then(linkShareRepository).should().save(captor.capture());
        return captor.getValue();
    }

    private SettlementReport report(Integer homeworkRate) {
        return withId(SettlementReport.builder().tutoring(tutoring)
                .cycle(withId(Cycle.open(tutoring, 1, LocalDateTime.of(2026, 9, 1, 0, 0)), 88L))
                .completedCount(8).targetCount(8).canceledCount(0).homeworkRate(homeworkRate)
                .understandingHigh(2).understandingMedium(5).understandingLow(1).build(), REPORT_ID);
    }

    private SettlementReport reviewedReport(Integer homeworkRate) {
        SettlementReport report = report(homeworkRate);
        report.reviewComment("이번 달 서아는 …", NOW.minusHours(1));
        return report;
    }

    private SessionRecord sessionRecord(Understanding understanding, HomeworkResult previousHomeworkResult,
                                        String nextHomework) {
        return sessionRecord(understanding, previousHomeworkResult, nextHomework, "집중력이 좋았어요");
    }

    private SessionRecord sessionRecord(Understanding understanding, HomeworkResult previousHomeworkResult,
                                        String nextHomework, String observationMemo) {
        Session session = withId(Session.completeRegular(tutoring, null, null, LocalDate.of(2026, 10, 1)), SESSION_ID);
        return SessionRecord.create(session, understanding, previousHomeworkResult, nextHomework, observationMemo);
    }

    // 2026-10-08(목) 정규 회차를 선생님 사정으로 휴강하고 보낸 보강 요청
    private MakeupRequest makeupRequest() {
        Session canceled = withId(Session.cancelRegular(tutoring, null, null, LocalDate.of(2026, 10, 8),
                CancelReason.TEACHER, false, NOW.minusHours(1)), SESSION_ID);
        MakeupCandidate candidate = new MakeupCandidate(LocalDate.of(2026, 10, 10), LocalTime.of(18, 0), LocalTime.of(19, 30));
        return withId(MakeupRequest.send(canceled, List.of(candidate), NOW.minusHours(1)), MAKEUP_REQUEST_ID);
    }

    private Invoice invoice(InvoiceKind kind, int amount) {
        TutoringPolicy policy = TutoringPolicy.builder().tutoring(tutoring).effectiveCycleNo(1)
                .settlementSessionCnt(8).paymentTiming(PaymentTiming.PREPAID).tuitionFee(amount)
                .bankCode("004").bankName("국민은행").accountNumber("000000-00-000001").accountHolder("한서윤").build();
        return withId(Invoice.issue(policy, 2L, REPORT_ID, kind, amount,
                InvoiceSnapshot.of(policy, 8, LocalDate.of(2026, 9, 1), List.of())), INVOICE_ID);
    }

    private static <T> T withId(T entity, Long id) {
        ReflectionTestUtils.setField(entity, "id", id);
        return entity;
    }

    private static void assertErrorCode(ThrowingCallable call, String code) {
        assertThatThrownBy(call)
                .isInstanceOf(ProjectException.class)
                .extracting(e -> ((ProjectException) e).getErrorCode().getCode())
                .isEqualTo(code);
    }
}
