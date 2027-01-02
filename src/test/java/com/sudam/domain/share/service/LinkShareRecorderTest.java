package com.sudam.domain.share.service;

import com.sudam.domain.participant.entity.Participant;
import com.sudam.domain.participant.enums.ParticipantLabel;
import com.sudam.domain.payment.PaymentFixtures;
import com.sudam.domain.share.entity.LinkShare;
import com.sudam.domain.share.enums.ShareKind;
import com.sudam.domain.share.enums.ShareSourceType;
import com.sudam.domain.share.enums.ShareStatus;
import com.sudam.domain.share.repository.LinkShareRepository;
import com.sudam.domain.tutoring.entity.Tutoring;
import com.sudam.domain.user.enums.Subject;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.then;

@ExtendWith(MockitoExtension.class)
@DisplayName("LinkShareRecorder 공유 기록")
class LinkShareRecorderTest {

    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 1, 10, 0);

    @Mock private LinkShareRepository linkShareRepository;
    @Captor private ArgumentCaptor<List<LinkShare>> sharesCaptor;
    @InjectMocks private LinkShareRecorder linkShareRecorder;

    @Test
    @DisplayName("선불 첫 청구는 카톡을 받을 수 있는 학부모마다 FIRST_INVOICE '발송 전' 기록을 남기고, 학생 · 링크 없는 학부모는 건너뛴다")
    void 첫_교육비_안내_발송_전() {
        // given
        Tutoring tutoring = Tutoring.builder().teacher(PaymentFixtures.teacher(1L, "한서윤"))
                .subjects(List.of(Subject.MATH)).studentName("박도윤").gradeLevel(10).gradeSchoolYear(2026).build();
        Participant mother = Participant.createParent(tutoring, ParticipantLabel.MOTHER, "01024680525");
        mother.issueLinkToken("tokenA", NOW);
        Participant father = Participant.createParent(tutoring, ParticipantLabel.FATHER, "01013572468");
        Participant student = Participant.createStudent(tutoring, "01098765432");
        student.issueLinkToken("tokenS", NOW);

        // when
        linkShareRecorder.requestFirstInvoice(List.of(mother, father, student), 502L, NOW);

        // then
        then(linkShareRepository).should().saveAll(sharesCaptor.capture());
        assertThat(sharesCaptor.getValue()).singleElement().satisfies(share -> {
            assertThat(share.getParticipant()).isSameAs(mother);
            assertThat(share.getKind()).isEqualTo(ShareKind.FIRST_INVOICE);
            assertThat(share.getSourceType()).isEqualTo(ShareSourceType.INVOICE);
            assertThat(share.getSourceId()).isEqualTo(502L);
            assertThat(share.getStatus()).isEqualTo(ShareStatus.REQUESTED);
            assertThat(share.getRequestedAt()).isEqualTo(NOW);
        });
    }
}
