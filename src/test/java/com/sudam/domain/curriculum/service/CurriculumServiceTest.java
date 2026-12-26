package com.sudam.domain.curriculum.service;

import com.sudam.domain.consult.entity.ConsultStudent;
import com.sudam.domain.curriculum.CurriculumFixtures;
import com.sudam.domain.curriculum.dto.request.CurriculumEditRequest;
import com.sudam.domain.curriculum.dto.response.CurriculumResponse;
import com.sudam.domain.curriculum.entity.Curriculum;
import com.sudam.domain.curriculum.enums.CurriculumTextbookRole;
import com.sudam.domain.curriculum.exception.CurriculumException;
import com.sudam.domain.curriculum.repository.CurriculumRepository;
import com.sudam.domain.payment.PaymentFixtures;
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

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;

@ExtendWith(MockitoExtension.class)
@DisplayName("CurriculumService 커리큘럼 보기 · 고치기")
class CurriculumServiceTest {

    private static final Long TEACHER_ID = 1L;
    private static final Long CURRICULUM_ID = 30L;
    private static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");
    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 16, 15, 0);

    @Mock private CurriculumRepository curriculumRepository;

    private CurriculumService service;
    private Curriculum curriculum;

    @BeforeEach
    void setUp() {
        service = new CurriculumService(curriculumRepository, Clock.fixed(NOW.atZone(SEOUL).toInstant(), SEOUL));
        TeacherProfile teacher = PaymentFixtures.teacher(TEACHER_ID, "한서윤");
        ConsultStudent student = CurriculumFixtures.consultStudent(12L, teacher, "계산 실수가 많아요");
        curriculum = CurriculumFixtures.generated(CURRICULUM_ID, teacher, student, NOW.minusDays(1));
    }

    @Test
    @DisplayName("보기는 머리 · 교재(첫 후보 선택) · 단계 · 수업 구성 · 일정 제안 · 메모 반영을 담는다")
    void 보기() {
        // given
        given(curriculumRepository.findById(CURRICULUM_ID)).willReturn(Optional.of(curriculum));

        // when
        CurriculumResponse response = service.get(TEACHER_ID, CURRICULUM_ID);

        // then
        assertThat(response.studentName()).isEqualTo("박도윤");
        assertThat(response.gradeLabel()).isEqualTo("중2");
        assertThat(response.subjectName()).isEqualTo("수학");
        assertThat(response.periodLabel()).isEqualTo("3개월");
        assertThat(response.frequencyLabel()).isEqualTo("주 2회");
        assertThat(response.totalLessons()).isEqualTo(24);
        assertThat(response.readOnly()).isFalse();
        assertThat(response.isAiDraft()).isTrue();
        assertThat(response.textbooks()).extracting(CurriculumResponse.Textbook::role)
                .containsExactly(CurriculumTextbookRole.MAIN_CANDIDATE, CurriculumTextbookRole.MAIN_CANDIDATE,
                        CurriculumTextbookRole.SUB);
        assertThat(response.textbooks()).extracting(CurriculumResponse.Textbook::isSelected)
                .containsExactly(true, false, false);
        assertThat(response.stages()).extracting(CurriculumResponse.Stage::periodLabel)
                .containsExactly("1~2주", "3~7주", "8~10주", "11~12주");
        assertThat(response.memoReflections()).contains("계산 실수가 많다고 하셨어요 → 매 수업 마지막 15분은 실수 유형 점검");
        assertThat(response.suggestion().settlementLessons()).isEqualTo(8);
    }

    @Test
    @DisplayName("수업 중인 과외용이면 targetTutoringId를 주고, 그 과외가 끝났거나 과외용이 아니면 null이다")
    void 어느_과외용인지() {
        // given
        given(curriculumRepository.findById(CURRICULUM_ID)).willReturn(Optional.of(curriculum));
        assertThat(service.get(TEACHER_ID, CURRICULUM_ID).targetTutoringId()).isNull();
        TeacherProfile teacher = PaymentFixtures.teacher(TEACHER_ID, "한서윤");
        Tutoring target = CurriculumFixtures.tutoring(10L, teacher);
        Curriculum forTutoring = CurriculumFixtures.generated(CURRICULUM_ID, teacher,
                CurriculumFixtures.consultStudentFor(12L, teacher, target), NOW.minusDays(1));
        given(curriculumRepository.findById(CURRICULUM_ID)).willReturn(Optional.of(forTutoring));

        // when
        CurriculumResponse response = service.get(TEACHER_ID, CURRICULUM_ID);

        // then
        assertThat(response.targetTutoringId()).isEqualTo(10L);
        assertThat(response.tutoringId()).isNull();
        assertThat(response.readOnly()).isFalse();
        target.end(NOW);
        assertThat(service.get(TEACHER_ID, CURRICULUM_ID).targetTutoringId()).isNull();
    }

    @Test
    @DisplayName("남의 커리큘럼이거나 한 번도 생성에 성공하지 못했으면 CURRICULUM404_1")
    void 없음() {
        // given
        given(curriculumRepository.findById(CURRICULUM_ID)).willReturn(Optional.of(curriculum));

        // when & then
        assertThatThrownBy(() -> service.get(99L, CURRICULUM_ID)).isInstanceOf(CurriculumException.class)
                .extracting("errorCode.code").isEqualTo("CURRICULUM404_1");
        ReflectionTestUtils.setField(curriculum, "generatedAt", null);
        assertThatThrownBy(() -> service.get(TEACHER_ID, CURRICULUM_ID)).isInstanceOf(CurriculumException.class);
    }

    @Test
    @DisplayName("주교재를 바꾸고 단계 내용을 고치면 AI 초안 표시가 사라지고 수정 시각이 남는다. 빈 내용은 이전 값을 둔다")
    void 고치기() {
        // given
        given(curriculumRepository.findByIdForUpdate(CURRICULUM_ID)).willReturn(Optional.of(curriculum));
        CurriculumEditRequest request = new CurriculumEditRequest(12L, List.of(
                new CurriculumEditRequest.StageEdit(1, "  진단 테스트 두 번  "),
                new CurriculumEditRequest.StageEdit(2, "   ")));

        // when
        CurriculumResponse response = service.edit(TEACHER_ID, CURRICULUM_ID, request);

        // then
        assertThat(response.textbooks()).extracting(CurriculumResponse.Textbook::isSelected)
                .containsExactly(false, true, false);
        assertThat(response.stages().get(0).content()).isEqualTo("진단 테스트 두 번");
        assertThat(response.stages().get(1).content()).isEqualTo("AI 내용2");
        assertThat(response.isAiDraft()).isFalse();
        assertThat(response.contentUpdatedAt()).isEqualTo(NOW);
    }

    @Test
    @DisplayName("주교재를 바꾸면 단계 내용에 쓰인 이전 주교재 이름이 새 주교재 이름으로 바뀐다")
    void 주교재_바꾸면_단계_글도_바뀜() {
        // given
        given(curriculumRepository.findByIdForUpdate(CURRICULUM_ID)).willReturn(Optional.of(curriculum));
        service.edit(TEACHER_ID, CURRICULUM_ID, new CurriculumEditRequest(null,
                List.of(new CurriculumEditRequest.StageEdit(1, "AI 주교재1로 개념 정리"))));

        // when
        CurriculumResponse response = service.edit(TEACHER_ID, CURRICULUM_ID, new CurriculumEditRequest(12L, null));

        // then
        assertThat(response.stages().get(0).content()).isEqualTo("AI 주교재2로 개념 정리");
    }

    @Test
    @DisplayName("과외에 연결된 커리큘럼은 과외 학생 이름을 보인다 (과외 만들기에서 이름을 바꾼 경우)")
    void 연결된_과외_학생_이름() {
        // given
        Tutoring renamed = Tutoring.builder().teacher(PaymentFixtures.teacher(TEACHER_ID, "한서윤"))
                .subjects(List.of(Subject.MATH)).studentName("김하늘").gradeLevel(8).gradeSchoolYear(2026).build();
        curriculum.linkTutoring(renamed, NOW);
        given(curriculumRepository.findById(CURRICULUM_ID)).willReturn(Optional.of(curriculum));

        // when
        CurriculumResponse response = service.get(TEACHER_ID, CURRICULUM_ID);

        // then
        assertThat(response.studentName()).isEqualTo("김하늘");
    }

    @Test
    @DisplayName("바뀐 것이 없으면 수정 시각을 남기지 않는다")
    void 고치기_변화_없음() {
        // given
        given(curriculumRepository.findByIdForUpdate(CURRICULUM_ID)).willReturn(Optional.of(curriculum));

        // when
        CurriculumResponse response = service.edit(TEACHER_ID, CURRICULUM_ID,
                new CurriculumEditRequest(11L, List.of(new CurriculumEditRequest.StageEdit(1, "AI 내용1"))));

        // then
        assertThat(response.isAiDraft()).isTrue();
        assertThat(response.contentUpdatedAt()).isNull();
    }

    @Test
    @DisplayName("부교재 · 없는 교재 · 없는 단계면 CURRICULUM400_1, 과외를 만든 뒤에도 고칠 수 있다")
    void 고치기_대상() {
        // given
        given(curriculumRepository.findByIdForUpdate(CURRICULUM_ID)).willReturn(Optional.of(curriculum));

        // when & then
        assertThatThrownBy(() -> service.edit(TEACHER_ID, CURRICULUM_ID, new CurriculumEditRequest(13L, null)))
                .isInstanceOf(CurriculumException.class)
                .extracting("errorCode.code").isEqualTo("CURRICULUM400_1");
        assertThatThrownBy(() -> service.edit(TEACHER_ID, CURRICULUM_ID,
                new CurriculumEditRequest(null, List.of(new CurriculumEditRequest.StageEdit(9, "a")))))
                .isInstanceOf(CurriculumException.class);

        ReflectionTestUtils.setField(curriculum, "tutoring", mock(Tutoring.class));
        CurriculumResponse response = service.edit(TEACHER_ID, CURRICULUM_ID,
                new CurriculumEditRequest(null, List.of(new CurriculumEditRequest.StageEdit(4, "기말 직전 모의 3회"))));
        assertThat(response.readOnly()).isTrue();
        assertThat(response.stages().get(3).content()).isEqualTo("기말 직전 모의 3회");
    }

    @Test
    @DisplayName("생성 중이면 고칠 수 없다: CURRICULUM409_1")
    void 생성_중() {
        // given
        curriculum.startGeneration();
        ReflectionTestUtils.setField(curriculum, "updatedAt", NOW.minusSeconds(10));
        given(curriculumRepository.findByIdForUpdate(CURRICULUM_ID)).willReturn(Optional.of(curriculum));

        // when & then
        assertThatThrownBy(() -> service.edit(TEACHER_ID, CURRICULUM_ID, new CurriculumEditRequest(12L, null)))
                .isInstanceOf(CurriculumException.class)
                .extracting("errorCode.code").isEqualTo("CURRICULUM409_1");
    }
}
