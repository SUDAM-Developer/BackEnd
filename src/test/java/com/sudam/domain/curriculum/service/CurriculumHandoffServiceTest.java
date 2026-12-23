package com.sudam.domain.curriculum.service;

import com.sudam.domain.consult.entity.ConsultStudent;
import com.sudam.domain.curriculum.CurriculumFixtures;
import com.sudam.domain.curriculum.dto.response.CurriculumHandoffResponse;
import com.sudam.domain.curriculum.entity.Curriculum;
import com.sudam.domain.curriculum.exception.CurriculumException;
import com.sudam.domain.curriculum.repository.CurriculumRepository;
import com.sudam.domain.payment.PaymentFixtures;
import com.sudam.domain.tutoring.dto.request.TutoringCreateRequest;
import com.sudam.domain.tutoring.dto.response.LastAccountResponse;
import com.sudam.domain.tutoring.entity.Tutoring;
import com.sudam.domain.tutoring.enums.PaymentTiming;
import com.sudam.domain.tutoring.enums.ProgressUnit;
import com.sudam.domain.tutoring.service.LastAccountService;
import com.sudam.domain.user.entity.TeacherProfile;
import com.sudam.domain.user.enums.Subject;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;

@ExtendWith(MockitoExtension.class)
@DisplayName("CurriculumHandoffService 이 커리큘럼으로 과외 만들기")
class CurriculumHandoffServiceTest {

    private static final Long TEACHER_ID = 1L;
    private static final Long CURRICULUM_ID = 30L;
    private static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");
    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 16, 15, 0);

    @Mock private CurriculumRepository curriculumRepository;
    @Mock private LastAccountService lastAccountService;

    private CurriculumHandoffService service;
    private Curriculum curriculum;

    @BeforeEach
    void setUp() {
        service = new CurriculumHandoffService(curriculumRepository, lastAccountService,
                Clock.fixed(NOW.atZone(SEOUL).toInstant(), SEOUL));
        TeacherProfile teacher = PaymentFixtures.teacher(TEACHER_ID, "한서윤");
        ConsultStudent student = CurriculumFixtures.consultStudent(12L, teacher, "계산 실수가 많아요");
        curriculum = CurriculumFixtures.generated(CURRICULUM_ID, teacher, student, NOW.minusDays(1));
    }

    @Test
    @DisplayName("과외 만들기 요청 모양으로 학생 · 주교재 + 부교재(시작 1) · 수 · 토 18:00–19:30 · 8회차 선불 360,000원을 채우고 ③을 남긴다")
    void 미리_채움() {
        // given
        given(curriculumRepository.findByIdForUpdate(CURRICULUM_ID)).willReturn(Optional.of(curriculum));
        given(lastAccountService.find(TEACHER_ID)).willReturn(new LastAccountResponse(null));

        // when
        CurriculumHandoffResponse response = service.handOff(TEACHER_ID, CURRICULUM_ID);

        // then
        assertThat(response.curriculumId()).isEqualTo(CURRICULUM_ID);
        assertThat(response.consultStudentId()).isEqualTo(12L);
        assertThat(response.student()).isEqualTo(new TutoringCreateRequest.Student("박도윤", 8, null,
                List.of(Subject.MATH), null));
        assertThat(response.textbooks()).containsExactly(
                new TutoringCreateRequest.TextbookItem("AI 주교재1", ProgressUnit.SECTION, null, 1),
                new TutoringCreateRequest.TextbookItem("AI 부교재", ProgressUnit.SECTION, null, 1));
        assertThat(response.schedules()).containsExactly(
                new TutoringCreateRequest.ScheduleItem(3, LocalTime.of(18, 0), LocalTime.of(19, 30)),
                new TutoringCreateRequest.ScheduleItem(6, LocalTime.of(18, 0), LocalTime.of(19, 30)));
        assertThat(response.policy()).isEqualTo(new TutoringCreateRequest.Policy(8, PaymentTiming.PREPAID, 360000));
        assertThat(response.account()).isNull();
        assertThat(curriculum.getHandedOffAt()).isEqualTo(NOW);
    }

    @Test
    @DisplayName("주교재를 바꿨으면 고른 주교재가 첫 교재이고, 지난 계좌가 있으면 채운다. 다시 불러도 처음 넘긴 시각은 그대로다")
    void 고른_주교재_계좌_다시() {
        // given
        curriculum.selectMainTextbook(curriculum.findMainCandidate(12L).orElseThrow());
        curriculum.handOff(NOW.minusHours(1));
        LastAccountResponse.Account account = new LastAccountResponse.Account("004", "국민은행", "123456-01-401492",
                "한서윤", 5L);
        given(curriculumRepository.findByIdForUpdate(CURRICULUM_ID)).willReturn(Optional.of(curriculum));
        given(lastAccountService.find(TEACHER_ID)).willReturn(new LastAccountResponse(account));

        // when
        CurriculumHandoffResponse response = service.handOff(TEACHER_ID, CURRICULUM_ID);

        // then
        assertThat(response.textbooks().get(0).name()).isEqualTo("AI 주교재2");
        assertThat(response.account()).isEqualTo(account);
        assertThat(curriculum.getHandedOffAt()).isEqualTo(NOW.minusHours(1));
    }

    @Test
    @DisplayName("수업 중인 과외용 커리큘럼이면 409_5이고 넘긴 시각을 남기지 않는다")
    void 기존_과외용이면_막음() {
        // given
        TeacherProfile teacher = PaymentFixtures.teacher(TEACHER_ID, "한서윤");
        curriculum = CurriculumFixtures.generated(CURRICULUM_ID, teacher, CurriculumFixtures.consultStudentFor(12L,
                teacher, CurriculumFixtures.tutoring(10L, teacher)), NOW.minusDays(1));
        given(curriculumRepository.findByIdForUpdate(CURRICULUM_ID)).willReturn(Optional.of(curriculum));

        // when & then
        assertThatThrownBy(() -> service.handOff(TEACHER_ID, CURRICULUM_ID)).isInstanceOf(CurriculumException.class)
                .extracting("errorCode.code").isEqualTo("CURRICULUM409_5");
        assertThat(curriculum.getHandedOffAt()).isNull();
    }

    @Test
    @DisplayName("남의 것 · 생성 전이면 404_1, 이미 과외로 만들었으면 409_3, 생성 중이면 409_1")
    void 막힘() {
        // given
        given(curriculumRepository.findByIdForUpdate(CURRICULUM_ID)).willReturn(Optional.of(curriculum));

        // when & then
        assertThatThrownBy(() -> service.handOff(99L, CURRICULUM_ID)).isInstanceOf(CurriculumException.class)
                .extracting("errorCode.code").isEqualTo("CURRICULUM404_1");

        curriculum.startGeneration();
        ReflectionTestUtils.setField(curriculum, "updatedAt", NOW.minusSeconds(5));
        assertThatThrownBy(() -> service.handOff(TEACHER_ID, CURRICULUM_ID)).isInstanceOf(CurriculumException.class)
                .extracting("errorCode.code").isEqualTo("CURRICULUM409_1");

        ReflectionTestUtils.setField(curriculum, "tutoring", mock(Tutoring.class));
        assertThatThrownBy(() -> service.handOff(TEACHER_ID, CURRICULUM_ID)).isInstanceOf(CurriculumException.class)
                .extracting("errorCode.code").isEqualTo("CURRICULUM409_3");

        ReflectionTestUtils.setField(curriculum, "generatedAt", null);
        assertThatThrownBy(() -> service.handOff(TEACHER_ID, CURRICULUM_ID)).isInstanceOf(CurriculumException.class)
                .extracting("errorCode.code").isEqualTo("CURRICULUM404_1");
    }
}
