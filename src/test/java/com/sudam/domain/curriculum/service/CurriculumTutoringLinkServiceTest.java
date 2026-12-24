package com.sudam.domain.curriculum.service;

import com.sudam.domain.consult.entity.ConsultStudent;
import com.sudam.domain.consult.repository.ConsultStudentRepository;
import com.sudam.domain.curriculum.CurriculumFixtures;
import com.sudam.domain.curriculum.dto.response.CurriculumResponse;
import com.sudam.domain.curriculum.entity.Curriculum;
import com.sudam.domain.curriculum.repository.CurriculumRepository;
import com.sudam.domain.payment.PaymentFixtures;
import com.sudam.domain.tutoring.entity.Tutoring;
import com.sudam.domain.tutoring.repository.TutoringRepository;
import com.sudam.domain.user.entity.TeacherProfile;
import com.sudam.domain.user.repository.TeacherProfileRepository;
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
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.lenient;

@ExtendWith(MockitoExtension.class)
@DisplayName("CurriculumTutoringLinkService 커리큘럼을 기존 과외에 연결")
class CurriculumTutoringLinkServiceTest {

    private static final Long TEACHER_ID = 1L;
    private static final Long CURRICULUM_ID = 30L;
    private static final Long TUTORING_ID = 10L;
    private static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");
    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 24, 15, 0);

    @Mock private CurriculumRepository curriculumRepository;
    @Mock private ConsultStudentRepository consultStudentRepository;
    @Mock private TeacherProfileRepository teacherProfileRepository;
    @Mock private TutoringRepository tutoringRepository;

    private CurriculumTutoringLinkService service;
    private TeacherProfile teacher;
    private Tutoring target;
    private ConsultStudent student;
    private Curriculum curriculum;

    @BeforeEach
    void setUp() {
        Clock clock = Clock.fixed(NOW.atZone(SEOUL).toInstant(), SEOUL);
        service = new CurriculumTutoringLinkService(teacherProfileRepository, tutoringRepository, curriculumRepository,
                new CurriculumLinker(curriculumRepository, consultStudentRepository),
                new CurriculumService(curriculumRepository, clock), clock);
        teacher = PaymentFixtures.teacher(TEACHER_ID, "한서윤");
        target = CurriculumFixtures.tutoring(TUTORING_ID, teacher);
        student = CurriculumFixtures.consultStudentFor(12L, teacher, target);
        curriculum = CurriculumFixtures.generated(CURRICULUM_ID, teacher, student, NOW.minusDays(1));
        givenCurriculum();
        lenient().when(tutoringRepository.findByIdForUpdate(TUTORING_ID)).thenReturn(Optional.of(target));
    }

    private void givenCurriculum() {
        lenient().when(curriculumRepository.findById(CURRICULUM_ID)).thenReturn(Optional.of(curriculum));
        lenient().when(curriculumRepository.findByIdForUpdate(CURRICULUM_ID)).thenReturn(Optional.of(curriculum));
    }

    @Test
    @DisplayName("프로필 → 상담 학생 → 커리큘럼 → 과외 순서로 잠그고 연결하면 읽기 전용이 된다")
    void 연결() {
        // when
        CurriculumResponse response = service.link(TEACHER_ID, CURRICULUM_ID);

        // then
        assertThat(response.tutoringId()).isEqualTo(TUTORING_ID);
        assertThat(response.readOnly()).isTrue();
        assertThat(curriculum.getTutoring()).isSameAs(target);
        assertThat(curriculum.getHandedOffAt()).isEqualTo(NOW);
        assertThat(student.isReadOnly()).isTrue();
        InOrder order = inOrder(teacherProfileRepository, consultStudentRepository, curriculumRepository,
                tutoringRepository);
        order.verify(teacherProfileRepository).findByIdForUpdate(TEACHER_ID);
        order.verify(consultStudentRepository).findByIdForUpdate(12L);
        order.verify(curriculumRepository).findByIdForUpdate(CURRICULUM_ID);
        order.verify(tutoringRepository).findByIdForUpdate(TUTORING_ID);
    }

    @Test
    @DisplayName("기존 과외용이 아니거나 그 과외가 끝났으면 404_2이고 연결하지 않는다")
    void 연결할_과외_없음() {
        // given
        target.end(NOW.minusHours(1));

        // when & then
        assertCode("CURRICULUM404_2");
        curriculum = CurriculumFixtures.generated(CURRICULUM_ID, teacher,
                CurriculumFixtures.consultStudent(12L, teacher, null), NOW.minusDays(1));
        givenCurriculum();
        assertCode("CURRICULUM404_2");
        assertThat(curriculum.isLinkedToTutoring()).isFalse();
    }

    @Test
    @DisplayName("그 과외에 다른 커리큘럼이 이미 연결됐으면 409_4다")
    void 다른_커리큘럼이_연결됨() {
        // given
        Curriculum linked = CurriculumFixtures.generated(29L, teacher,
                CurriculumFixtures.consultStudentFor(11L, teacher, target), NOW.minusDays(5));
        given(curriculumRepository.findByTutoringId(TUTORING_ID)).willReturn(Optional.of(linked));

        // when & then
        assertCode("CURRICULUM409_4");
        assertThat(curriculum.isLinkedToTutoring()).isFalse();
    }

    @Test
    @DisplayName("이미 연결한 커리큘럼을 다시 연결하면 409_3, 남의 것이면 404_1이다")
    void 다시_연결_남의_것() {
        // given
        service.link(TEACHER_ID, CURRICULUM_ID);

        // when & then
        assertCode("CURRICULUM409_3");
        assertThatThrownBy(() -> service.link(99L, CURRICULUM_ID)).extracting("errorCode.code")
                .isEqualTo("CURRICULUM404_1");
    }

    private void assertCode(String code) {
        assertThatThrownBy(() -> service.link(TEACHER_ID, CURRICULUM_ID)).extracting("errorCode.code").isEqualTo(code);
    }
}
