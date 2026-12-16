package com.sudam.domain.share.service.message;

import com.sudam.domain.consult.entity.ConsultStudent;
import com.sudam.domain.curriculum.CurriculumFixtures;
import com.sudam.domain.curriculum.entity.Curriculum;
import com.sudam.domain.curriculum.exception.code.CurriculumErrorCode;
import com.sudam.domain.curriculum.repository.CurriculumRepository;
import com.sudam.domain.participant.entity.Participant;
import com.sudam.domain.payment.PaymentFixtures;
import com.sudam.domain.share.dto.request.CreateShareRequest;
import com.sudam.domain.share.enums.ShareKind;
import com.sudam.domain.share.enums.ShareSourceType;
import com.sudam.domain.share.service.ShareLinkFactory;
import com.sudam.domain.tutoring.entity.Tutoring;
import com.sudam.domain.user.entity.TeacherProfile;
import com.sudam.domain.user.enums.Subject;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;

@ExtendWith(MockitoExtension.class)
@DisplayName("LessonPlanShareMessageStrategy 수업 계획서 다시 보내기 카톡")
class LessonPlanShareMessageStrategyTest {

    @Mock private CurriculumRepository curriculumRepository;
    @Mock private ShareRecipientFinder recipientFinder;

    private LessonPlanShareMessageStrategy strategy;
    private Tutoring tutoring;
    private Curriculum curriculum;

    @BeforeEach
    void setUp() {
        strategy = new LessonPlanShareMessageStrategy(curriculumRepository, recipientFinder,
                new ShareLinkFactory("https://sudam.app"));
        TeacherProfile teacher = PaymentFixtures.teacher(1L, "한서윤");
        tutoring = Tutoring.builder().teacher(teacher).subjects(List.of(Subject.MATH))
                .studentName("박도윤").gradeLevel(8).gradeSchoolYear(2026).build();
        ConsultStudent student = CurriculumFixtures.consultStudent(12L, teacher, null);
        curriculum = CurriculumFixtures.generated(30L, teacher, student, LocalDateTime.of(2026, 12, 10, 10, 0));
        ReflectionTestUtils.setField(curriculum, "tutoring", tutoring);
    }

    @Test
    @DisplayName("카드는 'OO 학생 수업 계획서' / '목표, 교재, 기간별 진도, 수업 구성을 확인해 주세요' / [수업 계획서 보기]이고 링크 루트(L-07)로 간다")
    void 카드() {
        // given
        given(curriculumRepository.findById(30L)).willReturn(Optional.of(curriculum));
        Participant parent = mock(Participant.class);
        given(parent.getLinkToken()).willReturn("tok");
        given(recipientFinder.find(tutoring, 5L)).willReturn(parent);

        // when
        ShareDraft draft = strategy.create(1L, new CreateShareRequest(ShareKind.LESSON_PLAN, 30L, 5L));

        // then
        assertThat(draft.recipient()).isSameAs(parent);
        assertThat(draft.sourceType()).isEqualTo(ShareSourceType.CURRICULUM);
        assertThat(draft.sourceId()).isEqualTo(30L);
        assertThat(draft.title()).isEqualTo("박도윤 학생 수업 계획서");
        assertThat(draft.description()).isEqualTo("목표, 교재, 기간별 진도, 수업 구성을 확인해 주세요");
        assertThat(draft.buttonTitle()).isEqualTo("수업 계획서 보기");
        assertThat(draft.url()).isEqualTo("https://sudam.app/l/tok");
    }

    @Test
    @DisplayName("남의 커리큘럼이거나 과외로 만들기 전이면 CURRICULUM404_1")
    void 남의_것_과외_전() {
        // given
        given(curriculumRepository.findById(30L)).willReturn(Optional.of(curriculum));

        // when & then
        assertThatThrownBy(() -> strategy.create(2L, new CreateShareRequest(ShareKind.LESSON_PLAN, 30L, 5L)))
                .extracting("errorCode").isEqualTo(CurriculumErrorCode.CURRICULUM_NOT_FOUND);

        ReflectionTestUtils.setField(curriculum, "tutoring", null);
        assertThatThrownBy(() -> strategy.create(1L, new CreateShareRequest(ShareKind.LESSON_PLAN, 30L, 5L)))
                .extracting("errorCode").isEqualTo(CurriculumErrorCode.CURRICULUM_NOT_FOUND);
    }

    @Test
    @DisplayName("LESSON_PLAN을 맡고 sourceId(커리큘럼)가 필요하다")
    void 종류_sourceId() {
        // when & then
        assertThat(strategy.kinds()).containsExactly(ShareKind.LESSON_PLAN);
        assertThat(strategy.requiresSourceId()).isTrue();
    }
}
