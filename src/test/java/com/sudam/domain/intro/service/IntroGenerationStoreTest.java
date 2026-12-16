package com.sudam.domain.intro.service;

import com.sudam.domain.intro.IntroFixtures;
import com.sudam.domain.intro.entity.TeacherIntro;
import com.sudam.domain.intro.entity.TeacherIntroSection;
import com.sudam.domain.intro.enums.IntroAiStatus;
import com.sudam.domain.intro.enums.IntroFillStatus;
import com.sudam.domain.intro.enums.IntroSectionKey;
import com.sudam.domain.intro.exception.IntroException;
import com.sudam.domain.intro.repository.TeacherIntroRepository;
import com.sudam.domain.payment.PaymentFixtures;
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
import java.util.Arrays;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;

@ExtendWith(MockitoExtension.class)
@DisplayName("IntroGenerationStore 소개서 생성 시작 · 끝 · 실패")
class IntroGenerationStoreTest {

    private static final Long TEACHER_ID = 1L;
    private static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");
    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 16, 15, 0);

    @Mock private TeacherIntroRepository introRepository;
    @Mock private TeacherProfileRepository teacherProfileRepository;

    private IntroGenerationStore store;
    private TeacherProfile teacher;

    @BeforeEach
    void setUp() {
        store = new IntroGenerationStore(introRepository, teacherProfileRepository,
                Clock.fixed(NOW.atZone(SEOUL).toInstant(), SEOUL));
        teacher = PaymentFixtures.teacher(TEACHER_ID, "한서윤");
    }

    private static Map<IntroSectionKey, String> newBodies() {
        return Arrays.stream(IntroSectionKey.values())
                .collect(Collectors.toMap(Function.identity(), key -> key.name() + " 새 본문"));
    }

    private static void pendingSince(TeacherIntro intro, LocalDateTime at) {
        ReflectionTestUtils.setField(intro, "aiStatus", IntroAiStatus.PENDING);
        ReflectionTestUtils.setField(intro, "updatedAt", at);
    }

    @Test
    @DisplayName("시작하면 PENDING이 되고, 프롬프트 재료에는 과목 · 입력만 있고 선생님 이름은 없다")
    void 시작() {
        // given
        TeacherIntro intro = IntroFixtures.intro(teacher);
        given(teacherProfileRepository.findById(TEACHER_ID)).willReturn(Optional.of(teacher));
        given(introRepository.findByTeacherIdForUpdate(TEACHER_ID)).willReturn(Optional.of(intro));

        // when
        IntroPromptInput input = store.start(TEACHER_ID);

        // then
        assertThat(intro.getAiStatus()).isEqualTo(IntroAiStatus.PENDING);
        assertThat(input.schoolMajor()).isEqualTo("이화여대 영어교육과");
        assertThat(IntroPrompt.system() + IntroPrompt.user(input)).doesNotContain("한서윤");
    }

    @Test
    @DisplayName("입력을 저장하지 않았으면 INTRO404_1")
    void 입력_없음() {
        // given
        given(teacherProfileRepository.findById(TEACHER_ID)).willReturn(Optional.of(teacher));
        given(introRepository.findByTeacherIdForUpdate(TEACHER_ID)).willReturn(Optional.empty());

        // when & then
        assertThatThrownBy(() -> store.start(TEACHER_ID))
                .isInstanceOf(IntroException.class)
                .extracting("errorCode.code").isEqualTo("INTRO404_1");
    }

    @Test
    @DisplayName("2분 안에 시작한 생성이 있으면 INTRO409_1")
    void 생성_중() {
        // given
        TeacherIntro intro = IntroFixtures.intro(teacher);
        pendingSince(intro, NOW.minusSeconds(30));
        given(teacherProfileRepository.findById(TEACHER_ID)).willReturn(Optional.of(teacher));
        given(introRepository.findByTeacherIdForUpdate(TEACHER_ID)).willReturn(Optional.of(intro));

        // when & then
        assertThatThrownBy(() -> store.start(TEACHER_ID))
                .isInstanceOf(IntroException.class)
                .extracting("errorCode.code").isEqualTo("INTRO409_1");
    }

    @Test
    @DisplayName("2분이 지난 PENDING은 멈춘 생성으로 보고 다시 시작한다")
    void 멈춘_생성() {
        // given
        TeacherIntro intro = IntroFixtures.intro(teacher);
        pendingSince(intro, NOW.minus(TeacherIntro.GENERATION_STALE_AFTER).minusSeconds(1));
        given(teacherProfileRepository.findById(TEACHER_ID)).willReturn(Optional.of(teacher));
        given(introRepository.findByTeacherIdForUpdate(TEACHER_ID)).willReturn(Optional.of(intro));

        // when
        store.start(TEACHER_ID);

        // then
        assertThat(intro.getAiStatus()).isEqualTo(IntroAiStatus.PENDING);
    }

    @Test
    @DisplayName("처음 끝내면 8칸을 만들고 DONE · 진단 시각 · 생성 시각을 남긴다")
    void 처음_완료() {
        // given
        TeacherIntro intro = IntroFixtures.intro(teacher);
        intro.startGeneration();
        given(introRepository.findByTeacherIdForUpdate(TEACHER_ID)).willReturn(Optional.of(intro));

        // when
        store.complete(TEACHER_ID, newBodies());

        // then
        assertThat(intro.getAiStatus()).isEqualTo(IntroAiStatus.DONE);
        assertThat(intro.getDiagnosedAt()).isEqualTo(NOW);
        assertThat(intro.getGeneratedAt()).isEqualTo(NOW);
        assertThat(intro.getSections()).hasSize(8).allMatch(TeacherIntroSection::isAiDraft);
        assertThat(intro.findSection(IntroSectionKey.PROOF).orElseThrow().getFillStatus())
                .isEqualTo(IntroFillStatus.BETTER_IF_WRITTEN);
    }

    @Test
    @DisplayName("다시 만들면 있던 칸을 제자리에서 덮어쓰고(고친 내용 사라짐) 처음 진단 시각은 그대로다")
    void 다시_만들기() {
        // given
        TeacherIntro intro = IntroFixtures.diagnosedAll(teacher);
        LocalDateTime firstDiagnosed = intro.getDiagnosedAt();
        TeacherIntroSection care = intro.findSection(IntroSectionKey.CARE).orElseThrow();
        care.edit("선생님이 고친 글");
        intro.startGeneration();
        given(introRepository.findByTeacherIdForUpdate(TEACHER_ID)).willReturn(Optional.of(intro));

        // when
        store.complete(TEACHER_ID, newBodies());

        // then
        assertThat(intro.getSections()).hasSize(8);
        assertThat(intro.findSection(IntroSectionKey.CARE).orElseThrow()).isSameAs(care);
        assertThat(care.getBody()).isEqualTo("CARE 새 본문");
        assertThat(care.isAiDraft()).isTrue();
        assertThat(care.getFillStatus()).isEqualTo(IntroFillStatus.SUDAM_FILLS);
        assertThat(intro.getDiagnosedAt()).isEqualTo(firstDiagnosed);
        assertThat(intro.getGeneratedAt()).isEqualTo(NOW);
    }

    @Test
    @DisplayName("실패하면 FAILED가 되고 이전 칸은 그대로다")
    void 실패() {
        // given
        TeacherIntro intro = IntroFixtures.diagnosedAll(teacher);
        intro.startGeneration();
        given(introRepository.findByTeacherIdForUpdate(TEACHER_ID)).willReturn(Optional.of(intro));

        // when
        store.fail(TEACHER_ID);

        // then
        assertThat(intro.getAiStatus()).isEqualTo(IntroAiStatus.FAILED);
        assertThat(intro.findSection(IntroSectionKey.CARE).orElseThrow().getBody()).isEqualTo("CARE 본문");
    }

    @Test
    @DisplayName("그사이 소개서가 지워졌으면(탈퇴) 끝 · 실패는 아무것도 하지 않는다")
    void 소개서_없음() {
        // given
        given(introRepository.findByTeacherIdForUpdate(TEACHER_ID)).willReturn(Optional.empty());

        // when & then (예외 없음)
        store.complete(TEACHER_ID, newBodies());
        store.fail(TEACHER_ID);
    }
}
