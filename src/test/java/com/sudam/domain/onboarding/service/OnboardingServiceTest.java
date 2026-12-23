package com.sudam.domain.onboarding.service;

import com.sudam.domain.curriculum.entity.Curriculum;
import com.sudam.domain.consult.entity.ConsultStudent;
import com.sudam.domain.consult.repository.ConsultStudentRepository;
import com.sudam.domain.curriculum.repository.CurriculumRepository;
import com.sudam.domain.intro.IntroFixtures;
import com.sudam.domain.intro.entity.TeacherIntro;
import com.sudam.domain.intro.entity.TeacherIntroSection;
import com.sudam.domain.intro.enums.IntroFillStatus;
import com.sudam.domain.intro.enums.IntroSectionKey;
import com.sudam.domain.intro.repository.TeacherIntroRepository;
import com.sudam.domain.onboarding.dto.response.OnboardingResponse;
import com.sudam.domain.onboarding.enums.OnboardingScreen;
import com.sudam.domain.onboarding.exception.OnboardingException;
import com.sudam.domain.onboarding.exception.code.OnboardingErrorCode;
import com.sudam.domain.payment.PaymentFixtures;
import com.sudam.domain.payment.config.PaymentProperties;
import com.sudam.domain.payment.dto.response.CurriculumPassResponse;
import com.sudam.domain.payment.dto.response.PaymentSummary;
import com.sudam.domain.payment.enums.CurriculumPassState;
import com.sudam.domain.payment.enums.IntroState;
import com.sudam.domain.payment.enums.PaymentProduct;
import com.sudam.domain.payment.enums.SubscriptionState;
import com.sudam.domain.payment.service.PaymentSummaryReader;
import com.sudam.domain.tutoring.entity.Tutoring;
import com.sudam.domain.tutoring.repository.TutoringRepository;
import com.sudam.domain.user.entity.TeacherProfile;
import com.sudam.domain.user.enums.OnboardingStage;
import com.sudam.domain.user.exception.UserException;
import com.sudam.domain.user.exception.code.UserErrorCode;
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
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;

@ExtendWith(MockitoExtension.class)
@DisplayName("OnboardingService 가입 단계 · 첫 과외 준비 상태")
class OnboardingServiceTest {

    private static final Long TEACHER_ID = 1L;
    private static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");
    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 14, 15, 0);

    @Mock private TeacherProfileRepository teacherProfileRepository;
    @Mock private TutoringRepository tutoringRepository;
    @Mock private TeacherIntroRepository teacherIntroRepository;
    @Mock private PaymentSummaryReader paymentSummaryReader;
    @Mock private ConsultStudentRepository consultStudentRepository;
    @Mock private CurriculumRepository curriculumRepository;

    private OnboardingService service;
    private TeacherProfile teacher;

    @BeforeEach
    void setUp() {
        Clock clock = Clock.fixed(NOW.atZone(SEOUL).toInstant(), SEOUL);
        PaymentProperties properties = new PaymentProperties(Map.of(PaymentProduct.BUNDLE, 12900), 7,
                new PaymentProperties.DepositAccount("", "", ""));
        service = new OnboardingService(teacherProfileRepository, tutoringRepository, teacherIntroRepository,
                consultStudentRepository, paymentSummaryReader, properties, clock, curriculumRepository);
        teacher = PaymentFixtures.teacher(TEACHER_ID, "한서윤");
    }

    private void givenPayment(IntroState introState, CurriculumPassResponse... passes) {
        given(paymentSummaryReader.summarize(teacher)).willReturn(new PaymentSummary(
                new PaymentSummary.Intro(introState, null),
                new PaymentSummary.Passes(passes.length, null, false, List.of(passes)),
                new PaymentSummary.Subscription(SubscriptionState.NONE, null, false)));
    }

    private void givenTutoring(boolean exists) {
        given(tutoringRepository.findTopByTeacherIdAndDeletedAtIsNullOrderByIdDesc(TEACHER_ID))
                .willReturn(exists ? Optional.of(mock(Tutoring.class)) : Optional.empty());
    }

    @Test
    @DisplayName("'첫 과외 준비'를 고르면 저장하고, 과외를 만든 적이 없으니 탭이 잠기고 카드 0/4 · ① 소개서 입력이 강조된다")
    void 첫_과외_준비() {
        // given
        given(teacherProfileRepository.findById(TEACHER_ID)).willReturn(Optional.of(teacher));
        givenPayment(IntroState.NONE);
        givenTutoring(false);

        // when
        OnboardingResponse response = service.chooseStage(TEACHER_ID, OnboardingStage.PREPARING);

        // then
        assertThat(teacher.getOnboardingStage()).isEqualTo(OnboardingStage.PREPARING);
        assertThat(response.tabsLocked()).isTrue();
        assertThat(response.card().completedCount()).isZero();
        assertThat(response.card().canHide()).isFalse();
        assertThat(response.card().steps()).extracting(OnboardingResponse.Step::highlight)
                .containsExactly(true, false, false, false);
        OnboardingResponse.Step first = response.card().steps().getFirst();
        assertThat(first.subtitle()).isEqualTo("무료 진단과 미리보기부터");
        assertThat(first.target().screen()).isEqualTo(OnboardingScreen.INTRO_INPUT);
        assertThat(response.card().steps().get(1).subtitle()).isEqualTo("학생을 찾으면 상담에서 들은 내용으로");
        assertThat(response.card().steps().get(3).target().screen()).isEqualTo(OnboardingScreen.STUDENT_INFO);
        assertThat(response.card().steps().get(1).target().consultStudentId()).isNull();
        assertThat(response.introCard()).isNull();
        assertThat(response.pass()).isNull();
    }

    @Test
    @DisplayName("상담 학생을 넣었으면 커리큘럼이 없는 동안 ② · ③은 마지막 상담 학생을 다시 열고, ①에는 상담 학생 ID가 없다")
    void 상담_학생_다시_열기() {
        // given
        teacher.chooseStage(OnboardingStage.PREPARING);
        given(teacherProfileRepository.findById(TEACHER_ID)).willReturn(Optional.of(teacher));
        givenPayment(IntroState.NONE);
        givenTutoring(false);
        ConsultStudent last = mock(ConsultStudent.class);
        given(last.getId()).willReturn(12L);
        given(consultStudentRepository.findTopByTeacherIdAndDeletedAtIsNullOrderByIdDesc(TEACHER_ID))
                .willReturn(Optional.of(last));

        // when
        OnboardingResponse response = service.get(TEACHER_ID);

        // then — 완료 판정은 커리큘럼 기준이라 아직 미완료다
        OnboardingResponse.Step second = response.card().steps().get(1);
        assertThat(second.target()).isEqualTo(OnboardingResponse.Target.consultStudent(OnboardingScreen.STUDENT_INFO, 12L));
        assertThat(second.done()).isFalse();
        assertThat(response.card().steps().get(2).target())
                .isEqualTo(OnboardingResponse.Target.consultStudent(OnboardingScreen.STUDENT_INFO, 12L));
        assertThat(response.card().steps().get(0).target().consultStudentId()).isNull();
    }

    @Test
    @DisplayName("'이미 과외 중'이면 잠금도 카드도 없다")
    void 이미_과외_중() {
        // given
        given(teacherProfileRepository.findById(TEACHER_ID)).willReturn(Optional.of(teacher));
        givenPayment(IntroState.NONE);

        // when
        OnboardingResponse response = service.chooseStage(TEACHER_ID, OnboardingStage.TEACHING);

        // then
        assertThat(response.stage()).isEqualTo(OnboardingStage.TEACHING);
        assertThat(response.tabsLocked()).isFalse();
        assertThat(response.card()).isNull();
    }

    @Test
    @DisplayName("과외를 한 번이라도 만들었으면 잠금이 풀리고, 카드는 남은 단계를 보여 주며 ④는 학생 탭으로 간다")
    void 과외를_만든_적_있음() {
        // given
        teacher.chooseStage(OnboardingStage.PREPARING);
        teacher.markFirstTutoringCreated(NOW.minusDays(1));
        given(teacherProfileRepository.findById(TEACHER_ID)).willReturn(Optional.of(teacher));
        givenPayment(IntroState.NONE);
        givenTutoring(true);

        // when
        OnboardingResponse response = service.get(TEACHER_ID);

        // then
        assertThat(response.tabsLocked()).isFalse();
        assertThat(response.card().steps().get(3).target().screen()).isEqualTo(OnboardingScreen.STUDENT_TAB);
    }

    @Test
    @DisplayName("소개서를 진단했으면 1/4이고 ①은 강조된 채 미리보기로 가며, 진단 카드에 채운 칸 수와 묶음 가격이 담긴다")
    void 진단_카드() {
        // given
        teacher.chooseStage(OnboardingStage.PREPARING);
        given(teacherProfileRepository.findById(TEACHER_ID)).willReturn(Optional.of(teacher));
        givenPayment(IntroState.DIAGNOSED);
        givenTutoring(false);
        TeacherIntro intro = IntroFixtures.diagnosed(teacher, IntroSectionKey.HEADLINE, IntroSectionKey.ABOUT);
        intro.getSections().add(TeacherIntroSection.draft(intro, IntroSectionKey.CARE, "관리", IntroFillStatus.SUDAM_FILLS));
        given(teacherIntroRepository.findByTeacherId(TEACHER_ID)).willReturn(Optional.of(intro));

        // when
        OnboardingResponse response = service.get(TEACHER_ID);

        // then
        assertThat(response.card().completedCount()).isEqualTo(1);
        assertThat(response.card().steps()).extracting(OnboardingResponse.Step::done)
                .containsExactly(true, false, false, false);
        assertThat(response.card().steps()).extracting(OnboardingResponse.Step::highlight)
                .containsExactly(true, false, false, false);
        assertThat(response.card().steps().getFirst().subtitle()).isEqualTo("진단 결과 보기 · 전문은 결제 후");
        assertThat(response.card().steps().getFirst().target().screen()).isEqualTo(OnboardingScreen.INTRO_PREVIEW);
        assertThat(response.introCard().state()).isEqualTo(IntroState.DIAGNOSED);
        assertThat(response.introCard().filledCount()).isEqualTo(2);
        assertThat(response.introCard().sectionCount()).isEqualTo(8);
        assertThat(response.introCard().price()).isEqualTo(12900);
    }

    @Test
    @DisplayName("진단한 뒤 묶음 입금 확인을 기다리는 중에도 ①은 완료이고 강조가 유지된다")
    void 진단_후_입금_대기() {
        // given
        teacher.chooseStage(OnboardingStage.PREPARING);
        given(teacherProfileRepository.findById(TEACHER_ID)).willReturn(Optional.of(teacher));
        givenPayment(IntroState.PENDING);
        givenTutoring(false);
        given(teacherIntroRepository.existsByTeacherIdAndDiagnosedAtIsNotNull(TEACHER_ID)).willReturn(true);

        // when
        OnboardingResponse response = service.get(TEACHER_ID);

        // then
        assertThat(response.card().completedCount()).isEqualTo(1);
        assertThat(response.card().steps().getFirst().done()).isTrue();
        assertThat(response.card().steps().getFirst().highlight()).isTrue();
    }

    @Test
    @DisplayName("진단 없이 묶음 입금 확인만 기다리는 중이면 ①은 미완료다")
    void 진단_없이_입금_대기() {
        // given
        teacher.chooseStage(OnboardingStage.PREPARING);
        given(teacherProfileRepository.findById(TEACHER_ID)).willReturn(Optional.of(teacher));
        givenPayment(IntroState.PENDING);
        givenTutoring(false);
        given(teacherIntroRepository.existsByTeacherIdAndDiagnosedAtIsNotNull(TEACHER_ID)).willReturn(false);

        // when
        OnboardingResponse response = service.get(TEACHER_ID);

        // then
        assertThat(response.card().completedCount()).isZero();
        assertThat(response.card().steps().getFirst().done()).isFalse();
        assertThat(response.card().steps().getFirst().highlight()).isTrue();
    }

    @Test
    @DisplayName("전문을 열지 않아도 진단하고 나머지 세 단계를 마치면 4/4라 강조가 없고 카드를 숨길 수 있다")
    void 진단만_하고_모두_완료() {
        // given
        teacher.chooseStage(OnboardingStage.PREPARING);
        given(teacherProfileRepository.findById(TEACHER_ID)).willReturn(Optional.of(teacher));
        givenPayment(IntroState.DIAGNOSED);
        givenTutoring(true);
        Curriculum curriculum = mock(Curriculum.class);
        given(curriculum.getId()).willReturn(30L);
        given(curriculumRepository.findTopByTeacherIdAndGeneratedAtIsNotNullAndDeletedAtIsNullOrderByIdDesc(TEACHER_ID))
                .willReturn(Optional.of(curriculum));
        given(curriculumRepository.existsByTeacherIdAndHandedOffAtIsNotNullAndDeletedAtIsNull(TEACHER_ID))
                .willReturn(true);
        given(curriculumRepository.existsByTeacherIdAndTutoringIsNotNullAndDeletedAtIsNull(TEACHER_ID))
                .willReturn(true);

        // when
        OnboardingResponse before = service.get(TEACHER_ID);
        OnboardingResponse hidden = service.hidePrepCard(TEACHER_ID);

        // then
        assertThat(before.card().completedCount()).isEqualTo(4);
        assertThat(before.card().canHide()).isTrue();
        assertThat(before.card().steps()).noneMatch(OnboardingResponse.Step::highlight);
        assertThat(hidden.card()).isNull();
    }

    @Test
    @DisplayName("소개서 전문이 열리면 ①이 완료되고 강조는 ②로 넘어가며, 쓸 수 있는 이용권이 있으면 ② 문구에 기한이 붙는다")
    void 전문_열림_이용권() {
        // given
        teacher.chooseStage(OnboardingStage.PREPARING);
        given(teacherProfileRepository.findById(TEACHER_ID)).willReturn(Optional.of(teacher));
        givenPayment(IntroState.UNLOCKED,
                new CurriculumPassResponse(20L, CurriculumPassState.USED, NOW.minusDays(1), false, false, "윤서아"),
                new CurriculumPassResponse(21L, CurriculumPassState.AVAILABLE, LocalDateTime.of(2027, 1, 3, 9, 0),
                        false, true, null));
        givenTutoring(false);

        // when
        OnboardingResponse response = service.get(TEACHER_ID);

        // then
        assertThat(response.card().completedCount()).isEqualTo(1);
        assertThat(response.card().steps()).extracting(OnboardingResponse.Step::done)
                .containsExactly(true, false, false, false);
        assertThat(response.card().steps()).extracting(OnboardingResponse.Step::highlight)
                .containsExactly(false, true, false, false);
        assertThat(response.card().steps().getFirst().target().screen()).isEqualTo(OnboardingScreen.INTRO_FULL);
        assertThat(response.card().steps().get(1).subtitle()).isEqualTo("학생 문의가 오면 · 이용권 1월 3일까지");
        assertThat(response.pass().passId()).isEqualTo(21L);
        assertThat(response.introCard()).isNull();
    }

    @Test
    @DisplayName("네 단계 전에 카드를 숨기면 ONBOARDING409_1이고, 숨긴 카드는 null이다")
    void 숨기기() {
        // given
        teacher.chooseStage(OnboardingStage.PREPARING);
        given(teacherProfileRepository.findById(TEACHER_ID)).willReturn(Optional.of(teacher));
        givenPayment(IntroState.UNLOCKED);
        givenTutoring(false);

        // when & then
        assertThatThrownBy(() -> service.hidePrepCard(TEACHER_ID))
                .isInstanceOf(OnboardingException.class)
                .extracting("errorCode").isEqualTo(OnboardingErrorCode.PREP_NOT_COMPLETED);

        ReflectionTestUtils.setField(teacher, "prepCardHiddenAt", NOW);
        assertThat(service.get(TEACHER_ID).card()).isNull();
    }

    @Test
    @DisplayName("프로필이 없으면 단계 선택은 USER404_2, 조회는 ONBOARDING404_1")
    void 프로필_없음() {
        // given
        given(teacherProfileRepository.findById(TEACHER_ID)).willReturn(Optional.empty());

        // when & then
        assertThatThrownBy(() -> service.chooseStage(TEACHER_ID, OnboardingStage.PREPARING))
                .isInstanceOf(UserException.class)
                .extracting("errorCode").isEqualTo(UserErrorCode.PROFILE_NOT_FOUND);
        assertThatThrownBy(() -> service.get(TEACHER_ID))
                .extracting("errorCode").isEqualTo(OnboardingErrorCode.TEACHER_PROFILE_NOT_FOUND);
    }

    @Test
    @DisplayName("커리큘럼을 받았으면 ②가 완료되고 ③은 그 커리큘럼(T-27)을 연다. ③ · ④ 완료는 과외로 넘기기 작업에서")
    void 커리큘럼_받음() {
        // given
        teacher.chooseStage(OnboardingStage.PREPARING);
        given(teacherProfileRepository.findById(TEACHER_ID)).willReturn(Optional.of(teacher));
        givenPayment(IntroState.UNLOCKED);
        givenTutoring(false);
        Curriculum curriculum = mock(Curriculum.class);
        given(curriculum.getId()).willReturn(30L);
        given(curriculumRepository.findTopByTeacherIdAndGeneratedAtIsNotNullAndDeletedAtIsNullOrderByIdDesc(TEACHER_ID))
                .willReturn(Optional.of(curriculum));

        // when
        OnboardingResponse response = service.get(TEACHER_ID);

        // then
        assertThat(response.card().completedCount()).isEqualTo(2);
        assertThat(response.card().steps().get(1).done()).isTrue();
        assertThat(response.card().steps().get(2).done()).isFalse();
        assertThat(response.card().steps().get(2).highlight()).isTrue();
        assertThat(response.card().steps().get(2).target()).isEqualTo(OnboardingResponse.Target.curriculum(30L));
    }

    @Test
    @DisplayName("[이 커리큘럼으로 과외 만들기]만 눌렀으면 ③ 완료, ④는 그 커리큘럼으로 과외 만들기를 다시 시작한다")
    void 넘기기만_누름() {
        // given
        teacher.chooseStage(OnboardingStage.PREPARING);
        given(teacherProfileRepository.findById(TEACHER_ID)).willReturn(Optional.of(teacher));
        givenPayment(IntroState.UNLOCKED);
        givenTutoring(false);
        Curriculum curriculum = mock(Curriculum.class);
        given(curriculum.getId()).willReturn(30L);
        given(curriculumRepository.findTopByTeacherIdAndGeneratedAtIsNotNullAndDeletedAtIsNullOrderByIdDesc(TEACHER_ID))
                .willReturn(Optional.of(curriculum));
        given(curriculumRepository.existsByTeacherIdAndHandedOffAtIsNotNullAndDeletedAtIsNull(TEACHER_ID))
                .willReturn(true);
        given(curriculumRepository
                .findTopByTeacherIdAndHandedOffAtIsNotNullAndTutoringIsNullAndDeletedAtIsNullOrderByIdDesc(TEACHER_ID))
                .willReturn(Optional.of(curriculum));

        // when
        OnboardingResponse response = service.get(TEACHER_ID);

        // then
        assertThat(response.card().completedCount()).isEqualTo(3);
        assertThat(response.card().steps().get(2).done()).isTrue();
        OnboardingResponse.Step fourth = response.card().steps().get(3);
        assertThat(fourth.done()).isFalse();
        assertThat(fourth.highlight()).isTrue();
        assertThat(fourth.target()).isEqualTo(
                OnboardingResponse.Target.curriculum(OnboardingScreen.TUTORING_FROM_CURRICULUM, 30L));
    }

    @Test
    @DisplayName("커리큘럼으로 만든 과외가 저장되면 ④까지 완료되고 ④는 학생 탭으로 간다")
    void 커리큘럼으로_만든_과외() {
        // given
        teacher.chooseStage(OnboardingStage.PREPARING);
        given(teacherProfileRepository.findById(TEACHER_ID)).willReturn(Optional.of(teacher));
        givenPayment(IntroState.UNLOCKED);
        givenTutoring(true);
        Curriculum curriculum = mock(Curriculum.class);
        given(curriculum.getId()).willReturn(30L);
        given(curriculumRepository.findTopByTeacherIdAndGeneratedAtIsNotNullAndDeletedAtIsNullOrderByIdDesc(TEACHER_ID))
                .willReturn(Optional.of(curriculum));
        given(curriculumRepository.existsByTeacherIdAndHandedOffAtIsNotNullAndDeletedAtIsNull(TEACHER_ID))
                .willReturn(true);
        given(curriculumRepository.existsByTeacherIdAndTutoringIsNotNullAndDeletedAtIsNull(TEACHER_ID))
                .willReturn(true);

        // when
        OnboardingResponse response = service.get(TEACHER_ID);

        // then
        assertThat(response.card().completedCount()).isEqualTo(4);
        assertThat(response.card().canHide()).isTrue();
        assertThat(response.card().steps().get(3).target()).isEqualTo(
                OnboardingResponse.Target.of(OnboardingScreen.STUDENT_TAB));
    }
}
