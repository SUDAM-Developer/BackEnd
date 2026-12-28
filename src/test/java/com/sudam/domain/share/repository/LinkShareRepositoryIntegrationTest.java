package com.sudam.domain.share.repository;

import com.sudam.domain.cycle.entity.Cycle;
import com.sudam.domain.makeup.entity.MakeupCandidate;
import com.sudam.domain.makeup.entity.MakeupRequest;
import com.sudam.domain.participant.entity.Participant;
import com.sudam.domain.participant.enums.NotificationConsent;
import com.sudam.domain.participant.enums.ParticipantLabel;
import com.sudam.domain.report.entity.SettlementReport;
import com.sudam.domain.report.entity.SettlementReportView;
import com.sudam.domain.session.entity.Session;
import com.sudam.domain.session.enums.CancelReason;
import com.sudam.domain.share.entity.LinkShare;
import com.sudam.domain.share.enums.ShareKind;
import com.sudam.domain.share.enums.ShareSourceType;
import com.sudam.domain.share.enums.ShareStatus;
import com.sudam.domain.tutoring.entity.Tutoring;
import com.sudam.domain.user.entity.TeacherProfile;
import com.sudam.domain.user.entity.User;
import com.sudam.domain.user.enums.Provider;
import com.sudam.domain.user.enums.Subject;
import com.sudam.global.config.JpaConfig;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 이전 REQUESTED 정리(dismissRequested)와 발송 기록 탭 조회를 실제 MySQL로 확인한다. 초대처럼 원인이 NULL인 공유도
 * NULL끼리 같은 원인으로 정리되는지, 확인함 판단(exists · not 조건)이 맞게 거르는지 본다
 * (SQL '= NULL'이나 exists는 Mock으로는 확인할 수 없다). 각 테스트는 롤백되어 데이터를 남기지 않는다.
 */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import(JpaConfig.class)
@DisplayName("LinkShareRepository (MySQL)")
class LinkShareRepositoryIntegrationTest {

    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 1, 20, 0);

    @Autowired private TestEntityManager em;
    @Autowired private LinkShareRepository linkShareRepository;

    private static final Pageable FIRST_PAGE = PageRequest.of(0, 20);

    private TeacherProfile teacher;
    private Tutoring tutoring;
    private Participant parent;

    @BeforeEach
    void setUp() {
        User user = em.persist(User.createTeacher(Provider.KAKAO, "link-share-it", "link-share-it@sudam.app"));
        teacher = em.persist(TeacherProfile.create(user, "한서윤", List.of(Subject.MATH), null));
        tutoring = em.persist(Tutoring.builder().teacher(teacher).subjects(List.of(Subject.MATH))
                .studentName("윤서아").gradeLevel(8).gradeSchoolYear(2026).build());
        parent = Participant.createParent(tutoring, ParticipantLabel.MOTHER, "01000000002");
        parent.issueLinkToken("link-share-it-token", NOW);
        em.persist(parent);
    }

    @Test
    @DisplayName("원인이 NULL인 초대는 같은 종류의 이전 REQUESTED만 DISMISSED가 되고 다른 종류는 그대로다")
    void 초대_이전_요청_정리() {
        // given
        LinkShare oldInvite = em.persist(LinkShare.request(parent, ShareKind.INVITE, null, null, NOW));
        LinkShare resend = em.persist(LinkShare.request(parent, ShareKind.INVITE_RESEND, null, null, NOW));
        em.flush();

        // when
        int dismissed = linkShareRepository.dismissRequested(ShareKind.INVITE, null, null, parent.getId());
        em.clear();

        // then
        assertThat(dismissed).isEqualTo(1);
        assertThat(em.find(LinkShare.class, oldInvite.getId()).getStatus()).isEqualTo(ShareStatus.DISMISSED);
        assertThat(em.find(LinkShare.class, resend.getId()).getStatus()).isEqualTo(ShareStatus.REQUESTED);
    }

    @Test
    @DisplayName("원인이 있는 공유는 같은 원인만 정리하고, 원인이 NULL인 행은 건드리지 않는다")
    void 원인_있는_요청_정리() {
        // given
        LinkShare sameInvoice = em.persist(LinkShare.request(parent, ShareKind.FIRST_INVOICE,
                ShareSourceType.INVOICE, 12L, NOW));
        LinkShare otherInvoice = em.persist(LinkShare.request(parent, ShareKind.FIRST_INVOICE,
                ShareSourceType.INVOICE, 13L, NOW));
        LinkShare noSource = em.persist(LinkShare.request(parent, ShareKind.FIRST_INVOICE, null, null, NOW));
        em.flush();

        // when
        int dismissed = linkShareRepository.dismissRequested(ShareKind.FIRST_INVOICE, ShareSourceType.INVOICE, 12L,
                parent.getId());
        em.clear();

        // then
        assertThat(dismissed).isEqualTo(1);
        assertThat(em.find(LinkShare.class, sameInvoice.getId()).getStatus()).isEqualTo(ShareStatus.DISMISSED);
        assertThat(em.find(LinkShare.class, otherInvoice.getId()).getStatus()).isEqualTo(ShareStatus.REQUESTED);
        assertThat(em.find(LinkShare.class, noSource.getId()).getStatus()).isEqualTo(ShareStatus.REQUESTED);
    }

    @Test
    @DisplayName("보강 요청별 마지막으로 보낸 보강 카톡 시각만 모으고, 안 보낸 카톡 · 다른 종류 · 보낸 적 없는 요청은 빠진다")
    void 마지막_보강_카톡_시각() {
        // given
        MakeupRequest shared = em.persist(makeupRequest(LocalDate.of(2026, 11, 20)));
        MakeupRequest notShared = em.persist(makeupRequest(LocalDate.of(2026, 11, 21)));
        sent(ShareKind.MAKEUP, ShareSourceType.MAKEUP_REQUEST, shared.getId(), NOW.minusDays(3));
        sent(ShareKind.MAKEUP, ShareSourceType.MAKEUP_REQUEST, shared.getId(), NOW.minusHours(1));
        em.persist(LinkShare.request(parent, ShareKind.MAKEUP, ShareSourceType.MAKEUP_REQUEST, shared.getId(), NOW));
        em.persist(LinkShare.request(parent, ShareKind.MAKEUP, ShareSourceType.MAKEUP_REQUEST, notShared.getId(),
                NOW));
        sent(ShareKind.LESSON_UPDATE, ShareSourceType.SESSION, notShared.getId(), NOW);
        em.flush();

        // when
        List<MakeupShareSentAt> found = linkShareRepository.findLastMakeupSentAt(
                List.of(shared.getId(), notShared.getId()));

        // then
        assertThat(found).containsExactly(new MakeupShareSentAt(shared.getId(), NOW.minusHours(1)));
    }

    @Nested
    @DisplayName("발송 기록 탭 조회")
    class History {

        @Test
        @DisplayName("정산 리포트는 그 학부모가 연 공유만 확인함이고, 열지 않은 공유는 보냄이다")
        void 정산_리포트() {
            // given
            SettlementReport opened = report(1);
            SettlementReport notOpened = report(2);
            em.persist(SettlementReportView.firstView(opened, parent, NOW));
            LinkShare openedShare = sent(ShareKind.SETTLEMENT_REPORT, ShareSourceType.REPORT, opened.getId(), NOW);
            LinkShare notOpenedShare = sent(ShareKind.SETTLEMENT_REPORT, ShareSourceType.REPORT, notOpened.getId(), NOW);
            em.flush();

            // when & then
            assertThat(ids(linkShareRepository.findConfirmedHistory(teacher.getId(), FIRST_PAGE)))
                    .containsExactly(openedShare.getId());
            assertThat(ids(linkShareRepository.findSentHistory(teacher.getId(), FIRST_PAGE)))
                    .containsExactly(notOpenedShare.getId());
        }

        @Test
        @DisplayName("초대를 수락한 학부모의 초대 공유와 서버가 남긴 초대 수락 기록(VIEWED)은 확인함이다")
        void 초대_수락() {
            // given
            ReflectionTestUtils.setField(parent, "notificationConsent", NotificationConsent.AGREED);
            LinkShare invite = sent(ShareKind.INVITE, null, null, NOW.minusHours(1));
            LinkShare accepted = em.persist(LinkShare.inviteAccepted(parent, NOW));
            em.flush();

            // when & then
            assertThat(ids(linkShareRepository.findConfirmedHistory(teacher.getId(), FIRST_PAGE)))
                    .containsExactly(accepted.getId(), invite.getId());
            assertThat(ids(linkShareRepository.findSentHistory(teacher.getId(), FIRST_PAGE))).isEmpty();
        }

        @Test
        @DisplayName("보강은 학부모가 답한(다른 날짜 요청) 공유만 확인함이고, 답하지 않은 공유는 보냄이다")
        void 보강_답변() {
            // given
            MakeupRequest answered = em.persist(makeupRequest(LocalDate.of(2026, 11, 20)));
            answered.requestOtherDate(NOW);
            MakeupRequest waiting = em.persist(makeupRequest(LocalDate.of(2026, 11, 21)));
            LinkShare answeredShare = sent(ShareKind.MAKEUP, ShareSourceType.MAKEUP_REQUEST, answered.getId(), NOW);
            LinkShare waitingShare = sent(ShareKind.MAKEUP, ShareSourceType.MAKEUP_REQUEST, waiting.getId(), NOW);
            em.flush();

            // when & then
            assertThat(ids(linkShareRepository.findConfirmedHistory(teacher.getId(), FIRST_PAGE)))
                    .containsExactly(answeredShare.getId());
            assertThat(ids(linkShareRepository.findSentHistory(teacher.getId(), FIRST_PAGE)))
                    .containsExactly(waitingShare.getId());
        }

        @Test
        @DisplayName("보강 후보를 다시 보내면 다른 날짜 요청 전의 공유는 확인함으로 남고, 다시 보낸 뒤의 공유는 보냄이다")
        void 보강_다시_보내기() {
            // given: 공유 → 다른 날짜 요청 → 후보 다시 보내기 → 다시 공유
            MakeupRequest request = em.persist(makeupRequest(LocalDate.of(2026, 11, 20)));
            LinkShare oldShare = sent(ShareKind.MAKEUP, ShareSourceType.MAKEUP_REQUEST, request.getId(),
                    NOW.minusHours(2));
            request.requestOtherDate(NOW.minusHours(1));
            request.resend(List.of(new MakeupCandidate(NOW.toLocalDate().plusDays(5), LocalTime.of(20, 0),
                    LocalTime.of(21, 30))), NOW.minusMinutes(30), null);
            LinkShare newShare = sent(ShareKind.MAKEUP, ShareSourceType.MAKEUP_REQUEST, request.getId(), NOW);
            em.flush();

            // when & then
            assertThat(ids(linkShareRepository.findConfirmedHistory(teacher.getId(), FIRST_PAGE)))
                    .containsExactly(oldShare.getId());
            assertThat(ids(linkShareRepository.findSentHistory(teacher.getId(), FIRST_PAGE)))
                    .containsExactly(newShare.getId());
        }

        @Test
        @DisplayName("숙제 · 근황은 받는 사람이 그 회차 링크를 열면 확인함이 되고, 다른 회차 · 다른 종류 · 다른 사람의 공유는 보냄에 남는다")
        void 회차_링크_열람() {
            // given
            Participant student = Participant.createStudent(tutoring, "01000000004");
            student.issueLinkToken("link-share-it-student", NOW);
            em.persist(student);
            LinkShare opened = sent(ShareKind.HOMEWORK, ShareSourceType.SESSION, 301L, NOW);
            LinkShare otherSession = sent(ShareKind.HOMEWORK, ShareSourceType.SESSION, 302L, NOW.minusMinutes(1));
            LinkShare otherKind = sent(ShareKind.LESSON_UPDATE, ShareSourceType.SESSION, 301L, NOW.minusMinutes(2));
            LinkShare otherPerson = LinkShare.request(student, ShareKind.HOMEWORK, ShareSourceType.SESSION, 301L, NOW);
            otherPerson.markSentByWebhook("DirectChat", "hash-chat", NOW.minusMinutes(3));
            em.persist(otherPerson);
            em.flush();

            // when
            int viewed = linkShareRepository.markViewed(ShareKind.HOMEWORK, ShareSourceType.SESSION, 301L,
                    parent.getId(), NOW.plusMinutes(5));
            em.clear();

            // then
            assertThat(viewed).isEqualTo(1);
            assertThat(ids(linkShareRepository.findConfirmedHistory(teacher.getId(), FIRST_PAGE)))
                    .containsExactly(opened.getId());
            assertThat(ids(linkShareRepository.findSentHistory(teacher.getId(), FIRST_PAGE)))
                    .containsExactly(otherSession.getId(), otherKind.getId(), otherPerson.getId());
        }

        @Test
        @DisplayName("연 뒤 다시 보낸 공유는 다시 열기 전까지 보냄이고, 다시 열어도 처음 연 시각은 바뀌지 않는다")
        void 회차_링크_다시_보내기() {
            // given
            LinkShare first = sent(ShareKind.LESSON_UPDATE, ShareSourceType.SESSION, 301L, NOW);
            em.flush();
            linkShareRepository.markViewed(ShareKind.LESSON_UPDATE, ShareSourceType.SESSION, 301L, parent.getId(),
                    NOW.plusMinutes(1));
            LinkShare again = sent(ShareKind.LESSON_UPDATE, ShareSourceType.SESSION, 301L, NOW.plusHours(1));
            em.flush();

            // when & then: 다시 보낸 직후
            assertThat(ids(linkShareRepository.findSentHistory(teacher.getId(), FIRST_PAGE)))
                    .containsExactly(again.getId());

            // when & then: 다시 연 뒤
            linkShareRepository.markViewed(ShareKind.LESSON_UPDATE, ShareSourceType.SESSION, 301L, parent.getId(),
                    NOW.plusHours(2));
            em.clear();
            assertThat(ids(linkShareRepository.findSentHistory(teacher.getId(), FIRST_PAGE))).isEmpty();
            assertThat(em.find(LinkShare.class, first.getId()).getViewedAt()).isEqualTo(NOW.plusMinutes(1));
            assertThat(em.find(LinkShare.class, again.getId()).getViewedAt()).isEqualTo(NOW.plusHours(2));
        }

        @Test
        @DisplayName("[보냈어요]보다 먼저 열면 발송 전에 있다가, 보낸 것이 확인되는 순간 확인함이 된다")
        void 회차_링크_먼저_열기() {
            // given
            LinkShare share = em.persist(LinkShare.request(parent, ShareKind.HOMEWORK, ShareSourceType.SESSION, 301L,
                    NOW));
            em.flush();
            linkShareRepository.markViewed(ShareKind.HOMEWORK, ShareSourceType.SESSION, 301L, parent.getId(),
                    NOW.plusMinutes(1));
            em.clear();
            assertThat(ids(linkShareRepository.findNotSentHistory(teacher.getId(), FIRST_PAGE)))
                    .containsExactly(share.getId());

            // when
            em.find(LinkShare.class, share.getId()).markSentByTeacher(NOW.plusMinutes(2));
            em.flush();

            // then
            assertThat(ids(linkShareRepository.findConfirmedHistory(teacher.getId(), FIRST_PAGE)))
                    .containsExactly(share.getId());
        }

        @Test
        @DisplayName("보낸 것을 확인하는 처리와 링크 열기가 겹쳐도, 먼저 읽어 둔 공유를 저장하면서 연 시각을 지우지 않는다")
        void 회차_링크_열기와_보냄_확인_겹침() {
            // given: 웹훅이 공유를 읽은 뒤 저장하기 전에 학부모가 링크를 연다
            LinkShare loadedByWebhook = em.persist(LinkShare.request(parent, ShareKind.HOMEWORK,
                    ShareSourceType.SESSION, 301L, NOW));
            em.flush();
            linkShareRepository.markViewed(ShareKind.HOMEWORK, ShareSourceType.SESSION, 301L, parent.getId(),
                    NOW.plusMinutes(1));

            // when
            loadedByWebhook.markSentByWebhook("DirectChat", "hash-chat", NOW);
            em.flush();
            em.clear();

            // then
            assertThat(em.find(LinkShare.class, loadedByWebhook.getId()).getViewedAt())
                    .isEqualTo(NOW.plusMinutes(1));
        }

        @Test
        @DisplayName("아직 열지 않은 근황 공유는 보냄에만 나온다")
        void 근황() {
            // given
            LinkShare update = sent(ShareKind.LESSON_UPDATE, ShareSourceType.SESSION, 301L, NOW);
            em.flush();

            // when & then
            assertThat(ids(linkShareRepository.findSentHistory(teacher.getId(), FIRST_PAGE)))
                    .containsExactly(update.getId());
            assertThat(ids(linkShareRepository.findConfirmedHistory(teacher.getId(), FIRST_PAGE))).isEmpty();
        }

        @Test
        @DisplayName("REQUESTED는 발송 전에만 나오고, DISMISSED는 어느 탭에도 나오지 않는다")
        void 발송_전() {
            // given
            LinkShare requested = em.persist(LinkShare.request(parent, ShareKind.HOMEWORK, ShareSourceType.SESSION,
                    301L, NOW));
            LinkShare dismissed = LinkShare.request(parent, ShareKind.HOMEWORK, ShareSourceType.SESSION, 302L, NOW);
            ReflectionTestUtils.setField(dismissed, "status", ShareStatus.DISMISSED);
            em.persist(dismissed);
            em.flush();

            // when & then
            assertThat(ids(linkShareRepository.findNotSentHistory(teacher.getId(), FIRST_PAGE)))
                    .containsExactly(requested.getId());
            assertThat(ids(linkShareRepository.findSentHistory(teacher.getId(), FIRST_PAGE))).isEmpty();
            assertThat(ids(linkShareRepository.findConfirmedHistory(teacher.getId(), FIRST_PAGE))).isEmpty();
        }

        @Test
        @DisplayName("다른 선생님의 기록은 나오지 않고, 보낸 시각 최신순으로 페이지를 나누며 전체 건수를 센다")
        void 남의_기록_페이지() {
            // given
            LinkShare older = sent(ShareKind.LESSON_UPDATE, ShareSourceType.SESSION, 301L, NOW.minusDays(1));
            LinkShare newer = sent(ShareKind.LESSON_UPDATE, ShareSourceType.SESSION, 302L, NOW);
            em.persist(otherTeacherShare());
            em.flush();

            // when
            Page<LinkShare> first = linkShareRepository.findSentHistory(teacher.getId(), PageRequest.of(0, 1));

            // then
            assertThat(ids(first)).containsExactly(newer.getId());
            assertThat(first.getTotalElements()).isEqualTo(2);
            assertThat(first.hasNext()).isTrue();
            assertThat(ids(linkShareRepository.findSentHistory(teacher.getId(), PageRequest.of(1, 1))))
                    .containsExactly(older.getId());
        }
    }

    // 공유 창을 열고(REQUESTED) 보낸 것이 확인된(SENT) 기록. 종류와 상관없이 보낼 수 있는 웹훅 전이로 만든다.
    private LinkShare sent(ShareKind kind, ShareSourceType sourceType, Long sourceId, LocalDateTime sentAt) {
        LinkShare share = LinkShare.request(parent, kind, sourceType, sourceId, sentAt.minusMinutes(1));
        share.markSentByWebhook("DirectChat", "hash-chat", sentAt);
        return em.persist(share);
    }

    // 사이클 번호마다 하나씩 만드는 정산 리포트 (리포트는 사이클당 하나다)
    private SettlementReport report(int cycleNo) {
        Cycle cycle = em.persist(Cycle.open(tutoring, cycleNo, NOW.minusDays(30)));
        return em.persist(SettlementReport.builder().tutoring(tutoring).cycle(cycle)
                .completedCount(8).targetCount(8).canceledCount(0)
                .understandingHigh(2).understandingMedium(5).understandingLow(1).build());
    }

    // 휴강 회차를 저장하고 그 휴강의 보강 요청(SENT)을 만든다. 휴강 날짜는 요청마다 다르게 준다.
    private MakeupRequest makeupRequest(LocalDate canceledDate) {
        Session canceled = em.persist(Session.cancelRegular(tutoring, null, null, canceledDate,
                CancelReason.TEACHER, false, NOW.minusDays(1)));
        return MakeupRequest.send(canceled, List.of(new MakeupCandidate(NOW.toLocalDate().plusDays(3),
                LocalTime.of(20, 0), LocalTime.of(21, 30))), NOW.minusHours(2));
    }

    private LinkShare otherTeacherShare() {
        User otherUser = em.persist(User.createTeacher(Provider.KAKAO, "link-share-it-2", "link-share-it-2@sudam.app"));
        TeacherProfile other = em.persist(TeacherProfile.create(otherUser, "박지후", List.of(Subject.MATH), null));
        Tutoring otherTutoring = em.persist(Tutoring.builder().teacher(other).subjects(List.of(Subject.MATH))
                .studentName("김하린").gradeLevel(8).gradeSchoolYear(2026).build());
        Participant otherParent = Participant.createParent(otherTutoring, ParticipantLabel.MOTHER, "01000000003");
        otherParent.issueLinkToken("link-share-it-token-2", NOW);
        em.persist(otherParent);
        LinkShare share = LinkShare.request(otherParent, ShareKind.LESSON_UPDATE, ShareSourceType.SESSION, 401L,
                NOW.minusMinutes(1));
        share.markSentByWebhook("DirectChat", "hash-chat", NOW);
        return share;
    }

    private static List<Long> ids(Page<LinkShare> page) {
        return page.getContent().stream().map(LinkShare::getId).toList();
    }
}
