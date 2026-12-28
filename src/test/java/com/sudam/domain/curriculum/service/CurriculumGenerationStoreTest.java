package com.sudam.domain.curriculum.service;

import com.sudam.domain.consult.entity.ConsultStudent;
import com.sudam.domain.consult.enums.ConsultGoal;
import com.sudam.domain.consult.exception.ConsultException;
import com.sudam.domain.consult.repository.ConsultStudentRepository;
import com.sudam.domain.curriculum.CurriculumFixtures;
import com.sudam.domain.curriculum.config.CurriculumProperties;
import com.sudam.domain.curriculum.entity.Curriculum;
import com.sudam.domain.curriculum.enums.CurriculumAiStatus;
import com.sudam.domain.curriculum.exception.CurriculumException;
import com.sudam.domain.curriculum.repository.CurriculumRepository;
import com.sudam.domain.intro.dto.IntroChoice;
import com.sudam.domain.payment.PaymentFixtures;
import com.sudam.domain.payment.entity.CurriculumPass;
import com.sudam.domain.payment.enums.CurriculumPassState;
import com.sudam.domain.payment.enums.PaymentProduct;
import com.sudam.domain.payment.enums.PaymentRequestStatus;
import com.sudam.domain.payment.repository.CurriculumPassRepository;
import com.sudam.domain.payment.repository.PaymentRequestRepository;
import com.sudam.domain.tutoring.entity.Tutoring;
import com.sudam.domain.user.entity.TeacherProfile;
import com.sudam.domain.user.repository.TeacherProfileRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;

@ExtendWith(MockitoExtension.class)
@DisplayName("CurriculumGenerationStore 커리큘럼 생성 시작 · 끝 · 실패 · 이용권")
class CurriculumGenerationStoreTest {

    private static final Long TEACHER_ID = 1L;
    private static final Long CONSULT_ID = 12L;
    private static final Long CURRICULUM_ID = 30L;
    private static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");
    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 16, 15, 0);

    @Mock private ConsultStudentRepository consultStudentRepository;
    @Mock private CurriculumRepository curriculumRepository;
    @Mock private CurriculumPassRepository curriculumPassRepository;
    @Mock private PaymentRequestRepository paymentRequestRepository;
    @Mock private TeacherProfileRepository teacherProfileRepository;

    private CurriculumGenerationStore store;
    private TeacherProfile teacher;
    private ConsultStudent student;

    @BeforeEach
    void setUp() {
        store = new CurriculumGenerationStore(consultStudentRepository, curriculumRepository, curriculumPassRepository,
                paymentRequestRepository, teacherProfileRepository, new CurriculumProperties(45000),
                Clock.fixed(NOW.atZone(SEOUL).toInstant(), SEOUL));
        teacher = PaymentFixtures.teacher(TEACHER_ID, "한서윤");
        student = CurriculumFixtures.consultStudent(CONSULT_ID, teacher, "계산 실수가 많아요");
    }

    private CurriculumPass availablePass(long id) {
        return PaymentFixtures.pass(id, PaymentFixtures.request(id, teacher, PaymentProduct.CURRICULUM_PASS,
                NOW.minusDays(3)), NOW.minusDays(3));
    }

    private void studentFound() {
        given(consultStudentRepository.findByIdForUpdate(CONSULT_ID)).willReturn(Optional.of(student));
    }

    private void noPassAndPending(boolean pendingPass) {
        given(curriculumPassRepository.existsByTeacherIdAndUsedAtIsNullAndExpiresAtAfter(TEACHER_ID, NOW))
                .willReturn(false);
        given(paymentRequestRepository.findByTeacherIdAndProductAndStatus(TEACHER_ID, PaymentProduct.CURRICULUM_PASS,
                PaymentRequestStatus.PENDING))
                .willReturn(pendingPass ? Optional.of(PaymentFixtures.request(9L, teacher,
                        PaymentProduct.CURRICULUM_PASS, NOW)) : Optional.empty());
        if (!pendingPass) {
            given(paymentRequestRepository.findByTeacherIdAndProductAndStatus(TEACHER_ID, PaymentProduct.BUNDLE,
                    PaymentRequestStatus.PENDING)).willReturn(Optional.empty());
        }
    }

    @Test
    @DisplayName("처음이고 이용권이 있으면 PENDING 행을 만들고, 이용권은 아직 쓰지 않는다")
    void 처음_시작() {
        // given
        studentFound();
        given(curriculumRepository.findByConsultStudentIdForUpdate(CONSULT_ID)).willReturn(Optional.empty());
        given(curriculumPassRepository.existsByTeacherIdAndUsedAtIsNullAndExpiresAtAfter(TEACHER_ID, NOW))
                .willReturn(true);
        given(curriculumRepository.save(any(Curriculum.class))).willAnswer(invocation -> {
            Curriculum saved = invocation.getArgument(0);
            ReflectionTestUtils.setField(saved, "id", CURRICULUM_ID);
            return saved;
        });

        // when
        CurriculumGenerationStore.Started started = store.start(TEACHER_ID, CONSULT_ID);

        // then
        assertThat(started.curriculumId()).isEqualTo(CURRICULUM_ID);
        assertThat(started.input().studentName()).isEqualTo("박도윤");
        assertThat(started.input().gradeLabel()).isEqualTo("중2");
        assertThat(started.plan().totalLessons()).isEqualTo(24);
        then(curriculumPassRepository).should(never())
                .findFirstByTeacherIdAndUsedAtIsNullAndExpiresAtAfterOrderByExpiresAtAscIdAsc(any(), any());
    }

    @Test
    @DisplayName("이용권이 없으면 CURRICULUM402_1, 이용권 결제가 승인 대기면 402_2")
    void 이용권_없음() {
        // given
        studentFound();
        given(curriculumRepository.findByConsultStudentIdForUpdate(CONSULT_ID)).willReturn(Optional.empty());
        noPassAndPending(false);

        // when & then
        assertThatThrownBy(() -> store.start(TEACHER_ID, CONSULT_ID))
                .isInstanceOf(CurriculumException.class)
                .extracting("errorCode.code").isEqualTo("CURRICULUM402_1");
        then(curriculumRepository).should(never()).save(any());
    }

    @Test
    @DisplayName("이용권 결제가 승인 대기면 CURRICULUM402_2")
    void 입금_확인_중() {
        // given
        studentFound();
        given(curriculumRepository.findByConsultStudentIdForUpdate(CONSULT_ID)).willReturn(Optional.empty());
        noPassAndPending(true);

        // when & then
        assertThatThrownBy(() -> store.start(TEACHER_ID, CONSULT_ID))
                .isInstanceOf(CurriculumException.class)
                .extracting("errorCode.code").isEqualTo("CURRICULUM402_2");
    }

    @Test
    @DisplayName("같은 학생 다시 만들기는 이용권을 확인하지 않는다 (이미 쓴 이용권이 있음)")
    void 다시_만들기_차감_없음() {
        // given
        studentFound();
        Curriculum curriculum = CurriculumFixtures.generated(CURRICULUM_ID, teacher, student, NOW.minusDays(1));
        curriculum.attachPass(availablePass(5L));
        given(curriculumRepository.findByConsultStudentIdForUpdate(CONSULT_ID)).willReturn(Optional.of(curriculum));

        // when
        store.start(TEACHER_ID, CONSULT_ID);

        // then
        assertThat(curriculum.getAiStatus()).isEqualTo(CurriculumAiStatus.PENDING);
        then(curriculumPassRepository).shouldHaveNoInteractions();
    }

    @Test
    @DisplayName("남의 상담 학생이면 CONSULT404_1, 과외로 만든 뒤면 409_2, 2분 안에 생성 중이면 409_1")
    void 막힘() {
        // given: 남의 학생
        given(consultStudentRepository.findByIdForUpdate(CONSULT_ID)).willReturn(Optional.of(student));
        assertThatThrownBy(() -> store.start(99L, CONSULT_ID)).isInstanceOf(ConsultException.class)
                .extracting("errorCode.code").isEqualTo("CONSULT404_1");

        // given: 과외로 만든 뒤
        Curriculum linked = CurriculumFixtures.generated(CURRICULUM_ID, teacher, student, NOW.minusDays(1));
        ReflectionTestUtils.setField(linked, "tutoring", mock(Tutoring.class));
        given(curriculumRepository.findByConsultStudentIdForUpdate(CONSULT_ID)).willReturn(Optional.of(linked));
        assertThatThrownBy(() -> store.start(TEACHER_ID, CONSULT_ID)).isInstanceOf(CurriculumException.class)
                .extracting("errorCode.code").isEqualTo("CURRICULUM409_2");

        // given: 생성 중
        Curriculum generating = CurriculumFixtures.generated(CURRICULUM_ID, teacher, student, NOW.minusDays(1));
        generating.startGeneration();
        ReflectionTestUtils.setField(generating, "updatedAt", NOW.minusSeconds(20));
        given(curriculumRepository.findByConsultStudentIdForUpdate(CONSULT_ID)).willReturn(Optional.of(generating));
        assertThatThrownBy(() -> store.start(TEACHER_ID, CONSULT_ID)).isInstanceOf(CurriculumException.class)
                .extracting("errorCode.code").isEqualTo("CURRICULUM409_1");
    }

    @Test
    @DisplayName("2분이 지난 PENDING은 멈춘 생성으로 보고 다시 시작한다")
    void 멈춘_생성() {
        // given
        studentFound();
        Curriculum stuck = CurriculumFixtures.generated(CURRICULUM_ID, teacher, student, NOW.minusDays(1));
        stuck.attachPass(availablePass(5L));
        stuck.startGeneration();
        ReflectionTestUtils.setField(stuck, "updatedAt", NOW.minus(Curriculum.GENERATION_STALE_AFTER).minusSeconds(1));
        given(curriculumRepository.findByConsultStudentIdForUpdate(CONSULT_ID)).willReturn(Optional.of(stuck));

        // when & then (예외 없음)
        assertThat(store.start(TEACHER_ID, CONSULT_ID).curriculumId()).isEqualTo(CURRICULUM_ID);
    }

    @Test
    @DisplayName("목표를 여러 개 고르면 먼저 고른 목표가 기본 틀 기준이고, 목표 글에는 모두 들어간다")
    void 목표_복수() {
        // given
        ReflectionTestUtils.setField(student, "goals", List.of(new IntroChoice<>(ConsultGoal.SUNEUNG, null),
                new IntroChoice<>(ConsultGoal.OTHER, "논술"), new IntroChoice<>(ConsultGoal.BASICS, null)));

        // when
        CurriculumInput input = CurriculumGenerationStore.inputOf(student, NOW.toLocalDate());

        // then
        assertThat(input.goal()).isEqualTo(ConsultGoal.SUNEUNG);
        assertThat(input.goalLabel()).isEqualTo("수능 대비 · 논술 · 기초 다지기");
        assertThat(CurriculumRule.goalLine(input)).endsWith("수능 대비 · 논술 · 기초 다지기");
    }

    @Test
    @DisplayName("처음 끝내면 만료가 가장 가까운 이용권을 '사용함(학생 이름)'으로 바꾸고 커리큘럼을 채운다")
    void 처음_완료_이용권_사용() {
        // given
        Curriculum curriculum = Curriculum.startFor(teacher, student, CurriculumFixtures.plan());
        CurriculumPass pass = availablePass(5L);
        given(curriculumRepository.findByIdForUpdate(CURRICULUM_ID)).willReturn(Optional.of(curriculum));
        given(curriculumPassRepository.findFirstByTeacherIdAndUsedAtIsNullAndExpiresAtAfterOrderByExpiresAtAscIdAsc(
                TEACHER_ID, NOW)).willReturn(Optional.of(pass));

        // when
        store.complete(TEACHER_ID, CURRICULUM_ID, CurriculumFixtures.plan(), CurriculumFixtures.draft(4, "AI"),
                "박도윤");

        // then
        then(teacherProfileRepository).should().findByIdForUpdate(TEACHER_ID);
        assertThat(pass.stateAt(NOW)).isEqualTo(CurriculumPassState.USED);
        assertThat(pass.getUsedStudentName()).isEqualTo("박도윤");
        assertThat(curriculum.getPass()).isSameAs(pass);
        assertThat(curriculum.getAiStatus()).isEqualTo(CurriculumAiStatus.DONE);
        assertThat(curriculum.getGeneratedAt()).isEqualTo(NOW);
        assertThat(curriculum.getStages()).hasSize(4);
        assertThat(curriculum.getTextbooks()).hasSize(3);
        assertThat(curriculum.getGoal()).isEqualTo("중위권 → 12월 기말고사 내신 대비");
    }

    @Test
    @DisplayName("끝내기 직전에 이용권이 없어졌으면 CURRICULUM402_1 (이 트랜잭션은 롤백)")
    void 완료_직전_이용권_소진() {
        // given
        Curriculum curriculum = Curriculum.startFor(teacher, student, CurriculumFixtures.plan());
        given(curriculumRepository.findByIdForUpdate(CURRICULUM_ID)).willReturn(Optional.of(curriculum));
        given(curriculumPassRepository.findFirstByTeacherIdAndUsedAtIsNullAndExpiresAtAfterOrderByExpiresAtAscIdAsc(
                TEACHER_ID, NOW)).willReturn(Optional.empty());

        // when & then
        assertThatThrownBy(() -> store.complete(TEACHER_ID, CURRICULUM_ID, CurriculumFixtures.plan(),
                CurriculumFixtures.draft(4, "AI"), "박도윤"))
                .isInstanceOf(CurriculumException.class)
                .extracting("errorCode.code").isEqualTo("CURRICULUM402_1");
    }

    @Test
    @DisplayName("다시 만들어 끝내면 이용권을 찾지 않고, 처음 생성 시각은 그대로다")
    void 다시_만들기_완료() {
        // given
        Curriculum curriculum = CurriculumFixtures.generated(CURRICULUM_ID, teacher, student, NOW.minusDays(1));
        curriculum.attachPass(availablePass(5L));
        curriculum.startGeneration();
        given(curriculumRepository.findByIdForUpdate(CURRICULUM_ID)).willReturn(Optional.of(curriculum));

        // when
        store.complete(TEACHER_ID, CURRICULUM_ID, CurriculumFixtures.plan(), CurriculumFixtures.draft(4, "새"),
                "박도윤");

        // then
        then(curriculumPassRepository).shouldHaveNoInteractions();
        assertThat(curriculum.getGeneratedAt()).isEqualTo(NOW.minusDays(1));
        assertThat(curriculum.getStages().get(0).getName()).isEqualTo("새 단계1");
    }

    @Test
    @DisplayName("실패하면 FAILED로 두고 이전 단계는 그대로다")
    void 실패() {
        // given
        Curriculum curriculum = CurriculumFixtures.generated(CURRICULUM_ID, teacher, student, NOW.minusDays(1));
        curriculum.startGeneration();
        given(curriculumRepository.findByIdForUpdate(CURRICULUM_ID)).willReturn(Optional.of(curriculum));

        // when
        store.fail(CURRICULUM_ID);

        // then
        assertThat(curriculum.getAiStatus()).isEqualTo(CurriculumAiStatus.FAILED);
        assertThat(curriculum.getStages().get(0).getName()).isEqualTo("AI 단계1");
    }
}
