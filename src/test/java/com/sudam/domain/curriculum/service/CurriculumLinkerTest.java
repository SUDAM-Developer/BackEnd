package com.sudam.domain.curriculum.service;

import com.sudam.domain.consult.entity.ConsultStudent;
import com.sudam.domain.consult.repository.ConsultStudentRepository;
import com.sudam.domain.curriculum.CurriculumFixtures;
import com.sudam.domain.curriculum.entity.Curriculum;
import com.sudam.domain.curriculum.exception.CurriculumException;
import com.sudam.domain.curriculum.repository.CurriculumRepository;
import com.sudam.domain.payment.PaymentFixtures;
import com.sudam.domain.tutoring.entity.Tutoring;
import com.sudam.domain.user.entity.TeacherProfile;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDateTime;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;

@ExtendWith(MockitoExtension.class)
@DisplayName("CurriculumLinker 커리큘럼 → 과외 연결")
class CurriculumLinkerTest {

    private static final Long TEACHER_ID = 1L;
    private static final Long CURRICULUM_ID = 30L;
    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 16, 15, 0);

    @Mock private CurriculumRepository curriculumRepository;
    @Mock private ConsultStudentRepository consultStudentRepository;

    private CurriculumLinker linker;
    private ConsultStudent student;
    private Curriculum curriculum;

    @BeforeEach
    void setUp() {
        linker = new CurriculumLinker(curriculumRepository, consultStudentRepository);
        TeacherProfile teacher = PaymentFixtures.teacher(TEACHER_ID, "한서윤");
        student = CurriculumFixtures.consultStudent(12L, teacher, null);
        curriculum = CurriculumFixtures.generated(CURRICULUM_ID, teacher, student, NOW.minusDays(1));
    }

    private void found() {
        given(curriculumRepository.findById(CURRICULUM_ID)).willReturn(Optional.of(curriculum));
        given(curriculumRepository.findByIdForUpdate(CURRICULUM_ID)).willReturn(Optional.of(curriculum));
    }

    @Test
    @DisplayName("상담 학생을 먼저 잠그고 커리큘럼을 잠가 돌려준다")
    void 잠금_순서() {
        // given
        found();

        // when
        Curriculum locked = linker.lockForTutoring(TEACHER_ID, CURRICULUM_ID, NOW);

        // then
        assertThat(locked).isSameAs(curriculum);
        InOrder order = inOrder(consultStudentRepository, curriculumRepository);
        order.verify(consultStudentRepository).findByIdForUpdate(12L);
        order.verify(curriculumRepository).findByIdForUpdate(CURRICULUM_ID);
    }

    @Test
    @DisplayName("남의 것 · 생성 전이면 404_1, 이미 과외로 만들었으면 409_3, 생성 중이면 409_1")
    void 막힘() {
        // given
        given(curriculumRepository.findById(CURRICULUM_ID)).willReturn(Optional.of(curriculum));

        // when & then
        assertThatThrownBy(() -> linker.lockForTutoring(99L, CURRICULUM_ID, NOW))
                .isInstanceOf(CurriculumException.class).extracting("errorCode.code").isEqualTo("CURRICULUM404_1");

        given(curriculumRepository.findByIdForUpdate(CURRICULUM_ID)).willReturn(Optional.of(curriculum));
        curriculum.startGeneration();
        ReflectionTestUtils.setField(curriculum, "updatedAt", NOW.minusSeconds(5));
        assertThatThrownBy(() -> linker.lockForTutoring(TEACHER_ID, CURRICULUM_ID, NOW))
                .isInstanceOf(CurriculumException.class).extracting("errorCode.code").isEqualTo("CURRICULUM409_1");

        ReflectionTestUtils.setField(curriculum, "tutoring", mock(Tutoring.class));
        assertThatThrownBy(() -> linker.lockForTutoring(TEACHER_ID, CURRICULUM_ID, NOW))
                .isInstanceOf(CurriculumException.class).extracting("errorCode.code").isEqualTo("CURRICULUM409_3");
    }

    @Test
    @DisplayName("수업 중인 과외용 커리큘럼으로 새 과외를 만들면 409_5, 그 과외가 끝났으면 만들 수 있다")
    void 기존_과외용이면_새_과외를_막음() {
        // given
        TeacherProfile teacher = PaymentFixtures.teacher(TEACHER_ID, "한서윤");
        Tutoring target = CurriculumFixtures.tutoring(10L, teacher);
        curriculum = CurriculumFixtures.generated(CURRICULUM_ID, teacher,
                CurriculumFixtures.consultStudentFor(12L, teacher, target), NOW.minusDays(1));
        found();

        // when & then
        assertThatThrownBy(() -> linker.lockForTutoring(TEACHER_ID, CURRICULUM_ID, NOW))
                .isInstanceOf(CurriculumException.class).extracting("errorCode.code").isEqualTo("CURRICULUM409_5");
        assertThat(linker.lockForExistingTutoring(TEACHER_ID, CURRICULUM_ID, NOW)).isSameAs(curriculum);

        target.end(NOW);
        assertThat(linker.lockForTutoring(TEACHER_ID, CURRICULUM_ID, NOW)).isSameAs(curriculum);
    }

    @Test
    @DisplayName("연결하면 커리큘럼 · 상담 학생에 과외가 붙고, 넘긴 시각이 없으면 함께 남으며 상담 학생은 읽기 전용이 된다")
    void 연결() {
        // given
        Tutoring tutoring = mock(Tutoring.class);

        // when
        linker.link(curriculum, tutoring, NOW);

        // then
        assertThat(curriculum.getTutoring()).isSameAs(tutoring);
        assertThat(curriculum.getHandedOffAt()).isEqualTo(NOW);
        assertThat(curriculum.isLinkedToTutoring()).isTrue();
        assertThat(student.getTutoring()).isSameAs(tutoring);
        assertThat(student.isReadOnly()).isTrue();
    }
}
