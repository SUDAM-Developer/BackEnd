package com.sudam.domain.intro.service;

import com.sudam.domain.intro.IntroFixtures;
import com.sudam.domain.intro.config.IntroProperties;
import com.sudam.domain.intro.dto.IntroChoice;
import com.sudam.domain.intro.dto.IntroDraftInputs;
import com.sudam.domain.intro.dto.request.IntroChoiceRequest;
import com.sudam.domain.intro.dto.request.IntroDraftRequest;
import com.sudam.domain.intro.dto.request.IntroInputRequest;
import com.sudam.domain.intro.dto.response.IntroResponse;
import com.sudam.domain.intro.entity.TeacherIntro;
import com.sudam.domain.intro.entity.TeacherIntroInputDraft;
import com.sudam.domain.intro.enums.IntroAiStatus;
import com.sudam.domain.intro.enums.IntroCurrentStatus;
import com.sudam.domain.intro.enums.IntroExperience;
import com.sudam.domain.intro.enums.IntroFitStudent;
import com.sudam.domain.intro.enums.IntroLengthMode;
import com.sudam.domain.intro.enums.IntroSectionKey;
import com.sudam.domain.intro.enums.IntroStrength;
import com.sudam.domain.intro.enums.IntroStyle;
import com.sudam.domain.intro.enums.IntroTargetLevel;
import com.sudam.domain.intro.exception.IntroException;
import com.sudam.domain.intro.exception.code.IntroErrorCode;
import com.sudam.domain.intro.repository.TeacherIntroInputDraftRepository;
import com.sudam.domain.intro.repository.TeacherIntroRepository;
import com.sudam.domain.payment.PaymentFixtures;
import com.sudam.domain.payment.enums.IntroState;
import com.sudam.domain.payment.enums.PaymentProduct;
import com.sudam.domain.payment.enums.PaymentRequestStatus;
import com.sudam.domain.payment.repository.PaymentRequestRepository;
import com.sudam.domain.user.entity.TeacherProfile;
import com.sudam.domain.user.repository.TeacherProfileRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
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
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.never;

@ExtendWith(MockitoExtension.class)
@DisplayName("IntroService 소개서 입력 · 조회 · 고치기 · 길이 · 복사")
class IntroServiceTest {

    private static final Long TEACHER_ID = 1L;
    private static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");
    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 14, 15, 0);

    @Mock private TeacherIntroRepository introRepository;
    @Mock private TeacherIntroInputDraftRepository draftRepository;
    @Mock private TeacherProfileRepository teacherProfileRepository;
    @Mock private PaymentRequestRepository paymentRequestRepository;

    private IntroService service;
    private TeacherProfile teacher;

    @BeforeEach
    void setUp() {
        Clock clock = Clock.fixed(NOW.atZone(SEOUL).toInstant(), SEOUL);
        IntroProperties properties = new IntroProperties(1200, new IntroProperties.TypicalLength(900, 2300),
                Map.of(IntroSectionKey.CARE, 70, IntroSectionKey.HEADLINE, 49));
        service = new IntroService(introRepository, draftRepository, teacherProfileRepository, paymentRequestRepository, properties,
                new IntroReferenceCatalog(List.of()), clock);
        teacher = PaymentFixtures.teacher(TEACHER_ID, "한서윤");
    }

    private static IntroInputRequest request() {
        return new IntroInputRequest(
                "  이화여대 영어교육과 ",
                new IntroChoiceRequest<>(IntroCurrentStatus.OTHER, " 대학원 재학 "),
                List.of(new IntroChoiceRequest<>(IntroTargetLevel.HIGH, "무시됨"),
                        new IntroChoiceRequest<>(IntroTargetLevel.OTHER, " 재수생 ")),
                List.of(new IntroChoiceRequest<>(IntroFitStudent.TOP_KEEP, null),
                        new IntroChoiceRequest<>(IntroFitStudent.SUNEUNG, null)),
                new IntroChoiceRequest<>(IntroExperience.ACADEMY_ASSISTANT, null),
                List.of(new IntroChoiceRequest<>(IntroStrength.EXAM_ANALYSIS, null)),
                new IntroChoiceRequest<>(IntroStyle.SCHOOL_EXAM, null),
                "   ");
    }

    private void bundleNotPending() {
        given(paymentRequestRepository.findByTeacherIdAndProductAndStatus(TEACHER_ID, PaymentProduct.BUNDLE,
                PaymentRequestStatus.PENDING)).willReturn(Optional.empty());
    }

    @Test
    @DisplayName("처음 저장하면 소개서를 만들고 값을 다듬는다: 앞뒤 공백 제거, 기타가 아니면 other 버림, 빈 한 줄은 null")
    void 입력_처음_저장() {
        // given
        given(teacherProfileRepository.findByIdForUpdate(TEACHER_ID)).willReturn(Optional.of(teacher));
        given(introRepository.findByTeacherId(TEACHER_ID)).willReturn(Optional.empty());
        given(introRepository.save(any(TeacherIntro.class))).willAnswer(invocation -> invocation.getArgument(0));
        bundleNotPending();

        // when
        IntroResponse response = service.saveInputs(TEACHER_ID, request());

        // then
        ArgumentCaptor<TeacherIntro> saved = ArgumentCaptor.forClass(TeacherIntro.class);
        then(introRepository).should().save(saved.capture());
        TeacherIntro intro = saved.getValue();
        assertThat(intro.getSchoolMajor()).isEqualTo("이화여대 영어교육과");
        assertThat(intro.getInputs().currentStatus().other()).isEqualTo("대학원 재학");
        assertThat(intro.getInputs().targetLevels()).containsExactly(
                new IntroChoice<>(IntroTargetLevel.HIGH, null), new IntroChoice<>(IntroTargetLevel.OTHER, "재수생"));
        assertThat(intro.getAchievementLine()).isNull();
        assertThat(intro.getLengthMode()).isEqualTo(IntroLengthMode.NORMAL);

        assertThat(response.status()).isEqualTo(IntroState.NONE);
        assertThat(response.inputs().schoolMajor()).isEqualTo("이화여대 영어교육과");
        assertThat(response.inputs().fitStudents()).extracting(IntroChoice::code)
                .containsExactly(IntroFitStudent.TOP_KEEP, IntroFitStudent.SUNEUNG);
        // 배열로 옮기기 전 화면을 위한 첫 번째 값
        assertThat(response.inputs().targetLevel()).isEqualTo(new IntroChoice<>(IntroTargetLevel.HIGH, null));
        assertThat(response.inputs().fitStudent()).isEqualTo(new IntroChoice<>(IntroFitStudent.TOP_KEEP, null));
        assertThat(response.sections()).isEmpty();
    }

    @Test
    @DisplayName("다시 저장하면 같은 소개서의 입력만 덮어쓰고 만든 칸은 그대로다")
    void 입력_덮어쓰기() {
        // given
        TeacherIntro intro = IntroFixtures.diagnosedAll(teacher);
        given(teacherProfileRepository.findByIdForUpdate(TEACHER_ID)).willReturn(Optional.of(teacher));
        given(introRepository.findByTeacherId(TEACHER_ID)).willReturn(Optional.of(intro));
        bundleNotPending();

        // when
        IntroResponse response = service.saveInputs(TEACHER_ID, request());

        // then
        then(introRepository).should(never()).save(any());
        assertThat(intro.getInputs().currentStatus().code()).isEqualTo(IntroCurrentStatus.OTHER);
        assertThat(response.status()).isEqualTo(IntroState.DIAGNOSED);
        assertThat(response.sections()).hasSize(8);
    }

    @Test
    @DisplayName("생성 중에는 입력을 바꿀 수 없다: INTRO409_1")
    void 입력_생성_중() {
        // given
        TeacherIntro intro = IntroFixtures.intro(teacher);
        ReflectionTestUtils.setField(intro, "aiStatus", IntroAiStatus.PENDING);
        given(teacherProfileRepository.findByIdForUpdate(TEACHER_ID)).willReturn(Optional.of(teacher));
        given(introRepository.findByTeacherId(TEACHER_ID)).willReturn(Optional.of(intro));

        // when & then
        assertThatThrownBy(() -> service.saveInputs(TEACHER_ID, request()))
                .isInstanceOf(IntroException.class)
                .extracting("errorCode").isEqualTo(IntroErrorCode.INTRO_GENERATING);
    }

    private static IntroDraftRequest draftRequest(String schoolMajor) {
        return new IntroDraftRequest(schoolMajor,
                new IntroDraftRequest.Choice<>(IntroCurrentStatus.ENROLLED, "버려질 값"),
                null,
                List.of(new IntroDraftRequest.Choice<>(null, null)),
                new IntroDraftRequest.Choice<>(IntroExperience.OTHER, " "),
                null, null, null);
    }

    @Test
    @DisplayName("일부 칸만 채워도 임시 저장하고, 고르지 않은 칸은 null(여러 개 고르는 칸은 빈 목록)로 돌려준다")
    void 임시_저장_처음() {
        // given
        given(teacherProfileRepository.findByIdForUpdate(TEACHER_ID)).willReturn(Optional.of(teacher));
        given(introRepository.findByTeacherId(TEACHER_ID)).willReturn(Optional.empty());
        given(draftRepository.findByTeacherId(TEACHER_ID)).willReturn(Optional.empty());
        given(draftRepository.save(any(TeacherIntroInputDraft.class))).willAnswer(call -> call.getArgument(0));
        bundleNotPending();

        // when
        IntroResponse response = service.saveDraft(TEACHER_ID, draftRequest("이화여대 "));

        // then
        assertThat(response.draft()).isEqualTo(new IntroResponse.Inputs("이화여대 ",
                new IntroChoice<>(IntroCurrentStatus.ENROLLED, null), List.of(), null, List.of(), null,
                new IntroChoice<>(IntroExperience.OTHER, " "), List.of(), null, null));
        assertThat(response.status()).isEqualTo(IntroState.NONE);
        assertThat(response.inputs()).isNull();
    }

    @Test
    @DisplayName("다시 임시 저장하면 같은 행을 덮어쓰고, 저장한 입력과 만든 칸은 바꾸지 않는다")
    void 임시_저장_덮어쓰기() {
        // given
        TeacherIntro intro = IntroFixtures.diagnosedAll(teacher);
        TeacherIntroInputDraft draft = TeacherIntroInputDraft.create(teacher, draftRequest("처음").toInputs());
        given(teacherProfileRepository.findByIdForUpdate(TEACHER_ID)).willReturn(Optional.of(teacher));
        given(introRepository.findByTeacherId(TEACHER_ID)).willReturn(Optional.of(intro));
        given(draftRepository.findByTeacherId(TEACHER_ID)).willReturn(Optional.of(draft));
        bundleNotPending();

        // when
        IntroResponse response = service.saveDraft(TEACHER_ID, draftRequest("다시"));

        // then
        then(draftRepository).should(never()).save(any());
        assertThat(draft.getInputs().schoolMajor()).isEqualTo("다시");
        assertThat(response.draft().schoolMajor()).isEqualTo("다시");
        assertThat(response.inputs().schoolMajor()).isEqualTo("이화여대 영어교육과");
        assertThat(response.sections()).hasSize(8);
    }

    @Test
    @DisplayName("생성 중에는 임시 저장도 할 수 없다: INTRO409_1")
    void 임시_저장_생성_중() {
        // given
        TeacherIntro intro = IntroFixtures.intro(teacher);
        ReflectionTestUtils.setField(intro, "aiStatus", IntroAiStatus.PENDING);
        given(teacherProfileRepository.findByIdForUpdate(TEACHER_ID)).willReturn(Optional.of(teacher));
        given(introRepository.findByTeacherId(TEACHER_ID)).willReturn(Optional.of(intro));

        // when & then
        assertThatThrownBy(() -> service.saveDraft(TEACHER_ID, draftRequest("이화여대")))
                .isInstanceOf(IntroException.class)
                .extracting("errorCode").isEqualTo(IntroErrorCode.INTRO_GENERATING);
        then(draftRepository).shouldHaveNoInteractions();
    }

    @Test
    @DisplayName("임시 저장할 때 프로필이 없으면 INTRO404_3")
    void 임시_저장_프로필_없음() {
        // given
        given(teacherProfileRepository.findByIdForUpdate(TEACHER_ID)).willReturn(Optional.empty());

        // when & then
        assertThatThrownBy(() -> service.saveDraft(TEACHER_ID, draftRequest("이화여대")))
                .isInstanceOf(IntroException.class)
                .extracting("errorCode").isEqualTo(IntroErrorCode.TEACHER_PROFILE_NOT_FOUND);
    }

    @Test
    @DisplayName("조회하면 작성 중인 입력을 draft로 돌려준다")
    void 조회_임시_저장() {
        // given
        given(teacherProfileRepository.findById(TEACHER_ID)).willReturn(Optional.of(teacher));
        given(introRepository.findByTeacherId(TEACHER_ID)).willReturn(Optional.empty());
        given(draftRepository.findByTeacherId(TEACHER_ID)).willReturn(
                Optional.of(TeacherIntroInputDraft.create(teacher, draftRequest("이화여대").toInputs())));
        bundleNotPending();

        // when
        IntroResponse response = service.get(TEACHER_ID);

        // then
        assertThat(response.draft().schoolMajor()).isEqualTo("이화여대");
        assertThat(response.inputs()).isNull();
    }

    @Test
    @DisplayName("입력을 정식으로 저장하면 임시 저장을 지우고 draft는 null이다")
    void 입력_저장하면_임시_저장_삭제() {
        // given
        TeacherIntroInputDraft draft = TeacherIntroInputDraft.create(teacher, draftRequest("이화여대").toInputs());
        given(teacherProfileRepository.findByIdForUpdate(TEACHER_ID)).willReturn(Optional.of(teacher));
        given(introRepository.findByTeacherId(TEACHER_ID)).willReturn(Optional.of(IntroFixtures.intro(teacher)));
        given(draftRepository.findByTeacherId(TEACHER_ID)).willReturn(Optional.of(draft));
        bundleNotPending();

        // when
        IntroResponse response = service.saveInputs(TEACHER_ID, request());

        // then
        then(draftRepository).should().delete(draft);
        assertThat(response.draft()).isNull();
    }

    @Test
    @DisplayName("프로필이 없으면 INTRO404_3")
    void 프로필_없음() {
        // given
        given(teacherProfileRepository.findById(TEACHER_ID)).willReturn(Optional.empty());

        // when & then
        assertThatThrownBy(() -> service.get(TEACHER_ID))
                .isInstanceOf(IntroException.class)
                .extracting("errorCode").isEqualTo(IntroErrorCode.TEACHER_PROFILE_NOT_FOUND);
    }

    @Test
    @DisplayName("소개서가 없으면 NONE이고 설정 숫자 · 프로필 과목만 준다")
    void 조회_없음() {
        // given
        given(teacherProfileRepository.findById(TEACHER_ID)).willReturn(Optional.of(teacher));
        given(introRepository.findByTeacherId(TEACHER_ID)).willReturn(Optional.empty());
        bundleNotPending();

        // when
        IntroResponse response = service.get(TEACHER_ID);

        // then
        assertThat(response.status()).isEqualTo(IntroState.NONE);
        assertThat(response.referenceCount()).isEqualTo(1200);
        assertThat(response.typicalLength().min()).isEqualTo(900);
        assertThat(response.subjects()).extracting(Enum::name).containsExactly("MATH");
        assertThat(response.inputs()).isNull();
        assertThat(response.sections()).isEmpty();
        assertThat(response.totalLength()).isZero();
    }

    @Test
    @DisplayName("사례 DB를 읽었으면 'N건'은 설정값이 아니라 읽은 사례 건수다")
    void 조회_사례_건수() {
        // given
        IntroProperties properties = new IntroProperties(1200, new IntroProperties.TypicalLength(900, 2300), Map.of());
        List<String> row = List.of("1", "수학", "고등", "구성", "강점", "방식", "있음", "장문");
        IntroService withCatalog = new IntroService(introRepository, draftRepository, teacherProfileRepository, paymentRequestRepository,
                properties, new IntroReferenceCatalog(List.of(row, row)),
                Clock.fixed(NOW.atZone(SEOUL).toInstant(), SEOUL));
        given(teacherProfileRepository.findById(TEACHER_ID)).willReturn(Optional.of(teacher));
        given(introRepository.findByTeacherId(TEACHER_ID)).willReturn(Optional.empty());
        bundleNotPending();

        // when
        IntroResponse response = withCatalog.get(TEACHER_ID);

        // then
        assertThat(response.referenceCount()).isEqualTo(2);
    }

    @Test
    @DisplayName("결제 전에는 관리 방식 칸만 본문을 주고, 나머지는 잠그되 글자 수는 준다")
    void 조회_잠김() {
        // given
        given(teacherProfileRepository.findById(TEACHER_ID)).willReturn(Optional.of(teacher));
        given(introRepository.findByTeacherId(TEACHER_ID)).willReturn(Optional.of(IntroFixtures.diagnosedAll(teacher)));
        bundleNotPending();

        // when
        IntroResponse response = service.get(TEACHER_ID);

        // then
        assertThat(response.status()).isEqualTo(IntroState.DIAGNOSED);
        assertThat(response.sections()).extracting(IntroResponse.Section::sectionKey)
                .containsExactly(IntroSectionKey.values());
        assertThat(response.sections()).filteredOn(section -> section.body() != null)
                .extracting(IntroResponse.Section::sectionKey).containsExactly(IntroSectionKey.CARE);
        assertThat(response.sections()).filteredOn(IntroResponse.Section::isLocked).hasSize(7);
        assertThat(response.sections()).allSatisfy(section -> assertThat(section.length()).isPositive());
        assertThat(response.totalLength())
                .isEqualTo(response.sections().stream().mapToInt(IntroResponse.Section::length).sum());

        IntroResponse.Section care = response.sections().get(5);
        assertThat(care.title()).isEqualTo("관리 방식");
        assertThat(care.usagePercent()).isEqualTo(70);
        assertThat(care.core()).isTrue();
        assertThat(response.sections().get(3).usagePercent()).isNull();
    }

    @Test
    @DisplayName("결제 전인데 관리 방식 칸이 없으면 첫 칸을 공개한다")
    void 조회_잠김_관리_방식_없음() {
        // given
        given(teacherProfileRepository.findById(TEACHER_ID)).willReturn(Optional.of(teacher));
        given(introRepository.findByTeacherId(TEACHER_ID)).willReturn(Optional.of(
                IntroFixtures.diagnosed(teacher, IntroSectionKey.ABOUT, IntroSectionKey.HEADLINE)));
        bundleNotPending();

        // when
        IntroResponse response = service.get(TEACHER_ID);

        // then
        assertThat(response.sections()).extracting(IntroResponse.Section::sectionKey)
                .containsExactly(IntroSectionKey.HEADLINE, IntroSectionKey.ABOUT);
        assertThat(response.sections().get(0).body()).isEqualTo("HEADLINE 본문");
        assertThat(response.sections().get(1).body()).isNull();
    }

    @Test
    @DisplayName("묶음 결제 승인 대기면 진단했어도 PENDING이고 본문은 여전히 잠겨 있다")
    void 조회_승인_대기() {
        // given
        given(teacherProfileRepository.findById(TEACHER_ID)).willReturn(Optional.of(teacher));
        given(introRepository.findByTeacherId(TEACHER_ID)).willReturn(Optional.of(IntroFixtures.diagnosedAll(teacher)));
        given(paymentRequestRepository.findByTeacherIdAndProductAndStatus(TEACHER_ID, PaymentProduct.BUNDLE,
                PaymentRequestStatus.PENDING))
                .willReturn(Optional.of(PaymentFixtures.request(3L, teacher, PaymentProduct.BUNDLE, NOW)));

        // when
        IntroResponse response = service.get(TEACHER_ID);

        // then
        assertThat(response.status()).isEqualTo(IntroState.PENDING);
        assertThat(response.sections()).filteredOn(IntroResponse.Section::isLocked).hasSize(7);
    }

    @Test
    @DisplayName("결제 승인 후에는 UNLOCKED이고 모든 칸 본문을 준다 (결제 요청은 조회하지 않음)")
    void 조회_전문() {
        // given
        teacher.unlockIntro(NOW);
        given(teacherProfileRepository.findById(TEACHER_ID)).willReturn(Optional.of(teacher));
        given(introRepository.findByTeacherId(TEACHER_ID)).willReturn(Optional.of(IntroFixtures.diagnosedAll(teacher)));

        // when
        IntroResponse response = service.get(TEACHER_ID);

        // then
        assertThat(response.status()).isEqualTo(IntroState.UNLOCKED);
        assertThat(response.sections()).noneMatch(IntroResponse.Section::isLocked);
        assertThat(response.sections()).allSatisfy(section -> assertThat(section.body()).isNotNull());
        then(paymentRequestRepository).shouldHaveNoInteractions();
    }

    @Test
    @DisplayName("칸을 고치면 본문 앞뒤 공백을 지워 저장하고 AI 초안 배지를 뗀다")
    void 칸_고치기() {
        // given
        teacher.unlockIntro(NOW);
        TeacherIntro intro = IntroFixtures.diagnosedAll(teacher);
        given(teacherProfileRepository.findById(TEACHER_ID)).willReturn(Optional.of(teacher));
        given(introRepository.findByTeacherId(TEACHER_ID)).willReturn(Optional.of(intro));

        // when
        IntroResponse response = service.editSection(TEACHER_ID, IntroSectionKey.HEADLINE, "  고친 한 줄  ");

        // then
        IntroResponse.Section headline = response.sections().get(0);
        assertThat(headline.body()).isEqualTo("고친 한 줄");
        assertThat(headline.isAiDraft()).isFalse();
        assertThat(headline.length()).isEqualTo(6);
        assertThat(response.sections().get(1).isAiDraft()).isTrue();
    }

    @Test
    @DisplayName("결제 전에는 고칠 수 없다: INTRO403_1")
    void 칸_고치기_잠김() {
        // given
        given(teacherProfileRepository.findById(TEACHER_ID)).willReturn(Optional.of(teacher));
        given(introRepository.findByTeacherId(TEACHER_ID)).willReturn(Optional.of(IntroFixtures.diagnosedAll(teacher)));

        // when & then
        assertThatThrownBy(() -> service.editSection(TEACHER_ID, IntroSectionKey.CARE, "고침"))
                .isInstanceOf(IntroException.class)
                .extracting("errorCode").isEqualTo(IntroErrorCode.INTRO_LOCKED);
    }

    @Test
    @DisplayName("소개서가 없으면 INTRO404_1")
    void 칸_고치기_소개서_없음() {
        // given
        teacher.unlockIntro(NOW);
        given(teacherProfileRepository.findById(TEACHER_ID)).willReturn(Optional.of(teacher));
        given(introRepository.findByTeacherId(TEACHER_ID)).willReturn(Optional.empty());

        // when & then
        assertThatThrownBy(() -> service.editSection(TEACHER_ID, IntroSectionKey.CARE, "고침"))
                .isInstanceOf(IntroException.class)
                .extracting("errorCode").isEqualTo(IntroErrorCode.INTRO_NOT_FOUND);
    }

    @Test
    @DisplayName("만들어지지 않은 칸이면 INTRO404_2")
    void 칸_고치기_칸_없음() {
        // given
        teacher.unlockIntro(NOW);
        given(teacherProfileRepository.findById(TEACHER_ID)).willReturn(Optional.of(teacher));
        given(introRepository.findByTeacherId(TEACHER_ID)).willReturn(Optional.of(
                IntroFixtures.diagnosed(teacher, IntroSectionKey.HEADLINE)));

        // when & then
        assertThatThrownBy(() -> service.editSection(TEACHER_ID, IntroSectionKey.PROOF, "고침"))
                .isInstanceOf(IntroException.class)
                .extracting("errorCode").isEqualTo(IntroErrorCode.SECTION_NOT_FOUND);
    }

    @Test
    @DisplayName("다시 만드는 중에는 고칠 수 없다: INTRO409_1")
    void 칸_고치기_생성_중() {
        // given
        teacher.unlockIntro(NOW);
        TeacherIntro intro = IntroFixtures.diagnosedAll(teacher);
        ReflectionTestUtils.setField(intro, "aiStatus", IntroAiStatus.PENDING);
        given(teacherProfileRepository.findById(TEACHER_ID)).willReturn(Optional.of(teacher));
        given(introRepository.findByTeacherId(TEACHER_ID)).willReturn(Optional.of(intro));

        // when & then
        assertThatThrownBy(() -> service.editSection(TEACHER_ID, IntroSectionKey.CARE, "고침"))
                .isInstanceOf(IntroException.class)
                .extracting("errorCode").isEqualTo(IntroErrorCode.INTRO_GENERATING);
    }

    @Test
    @DisplayName("길이를 짧게로 바꾼다")
    void 길이_바꾸기() {
        // given
        teacher.unlockIntro(NOW);
        given(teacherProfileRepository.findById(TEACHER_ID)).willReturn(Optional.of(teacher));
        given(introRepository.findByTeacherId(TEACHER_ID)).willReturn(Optional.of(IntroFixtures.diagnosedAll(teacher)));

        // when
        IntroResponse response = service.changeLength(TEACHER_ID, IntroLengthMode.SHORT);

        // then
        assertThat(response.lengthMode()).isEqualTo(IntroLengthMode.SHORT);
        assertThat(response.sections()).filteredOn(IntroResponse.Section::core).extracting(IntroResponse.Section::sectionKey)
                .containsExactly(IntroSectionKey.HEADLINE, IntroSectionKey.ABOUT, IntroSectionKey.STYLE,
                        IntroSectionKey.CARE, IntroSectionKey.GUIDE);
    }

    @Test
    @DisplayName("결제 전에는 길이를 바꿀 수 없다: INTRO403_1")
    void 길이_잠김() {
        // given
        given(teacherProfileRepository.findById(TEACHER_ID)).willReturn(Optional.of(teacher));
        given(introRepository.findByTeacherId(TEACHER_ID)).willReturn(Optional.of(IntroFixtures.diagnosedAll(teacher)));

        // when & then
        assertThatThrownBy(() -> service.changeLength(TEACHER_ID, IntroLengthMode.SHORT))
                .isInstanceOf(IntroException.class)
                .extracting("errorCode").isEqualTo(IntroErrorCode.INTRO_LOCKED);
    }

    @Test
    @DisplayName("복사하면 지금 시각을 남긴다")
    void 복사() {
        // given
        teacher.unlockIntro(NOW);
        given(teacherProfileRepository.findById(TEACHER_ID)).willReturn(Optional.of(teacher));
        given(introRepository.findByTeacherId(TEACHER_ID)).willReturn(Optional.of(IntroFixtures.diagnosedAll(teacher)));

        // when
        IntroResponse response = service.markCopied(TEACHER_ID);

        // then
        assertThat(response.copiedAt()).isEqualTo(NOW);
    }

    @Test
    @DisplayName("결제 전에는 복사를 기록할 수 없다: INTRO403_1")
    void 복사_잠김() {
        // given
        given(teacherProfileRepository.findById(TEACHER_ID)).willReturn(Optional.of(teacher));
        given(introRepository.findByTeacherId(TEACHER_ID)).willReturn(Optional.of(IntroFixtures.diagnosedAll(teacher)));

        // when & then
        assertThatThrownBy(() -> service.markCopied(TEACHER_ID))
                .isInstanceOf(IntroException.class)
                .extracting("errorCode").isEqualTo(IntroErrorCode.INTRO_LOCKED);
    }

    @Test
    @DisplayName("상태 우선순위는 UNLOCKED > PENDING > DIAGNOSED > NONE이다")
    void 상태_우선순위() {
        assertThat(IntroState.of(true, true, true)).isEqualTo(IntroState.UNLOCKED);
        assertThat(IntroState.of(false, true, true)).isEqualTo(IntroState.PENDING);
        assertThat(IntroState.of(false, true, false)).isEqualTo(IntroState.PENDING);
        assertThat(IntroState.of(false, false, true)).isEqualTo(IntroState.DIAGNOSED);
        assertThat(IntroState.of(false, false, false)).isEqualTo(IntroState.NONE);
    }
}
