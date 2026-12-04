package com.sudam.domain.share.repository;

import com.sudam.domain.participant.entity.Participant;
import com.sudam.domain.participant.enums.ParticipantLabel;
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
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;
import org.springframework.context.annotation.Import;

import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 이전 REQUESTED 정리(dismissRequested)를 실제 MySQL로 확인한다. 초대처럼 원인이 NULL인 공유도
 * NULL끼리 같은 원인으로 정리되는지 본다 (SQL '= NULL'은 항상 거짓이라 Mock으로는 확인할 수 없다).
 * 각 테스트는 롤백되어 데이터를 남기지 않는다.
 */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import(JpaConfig.class)
@DisplayName("LinkShareRepository 이전 REQUESTED 정리 (MySQL)")
class LinkShareRepositoryIntegrationTest {

    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 1, 20, 0);

    @Autowired private TestEntityManager em;
    @Autowired private LinkShareRepository linkShareRepository;

    private Participant parent;

    @BeforeEach
    void setUp() {
        User user = em.persist(User.createTeacher(Provider.KAKAO, "link-share-it", "link-share-it@sudam.app"));
        TeacherProfile teacher = em.persist(TeacherProfile.create(user, "한서윤", List.of(Subject.MATH), null));
        Tutoring tutoring = em.persist(Tutoring.builder().teacher(teacher).subjects(List.of(Subject.MATH))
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
}
